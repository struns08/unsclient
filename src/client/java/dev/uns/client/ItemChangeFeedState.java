package dev.uns.client;

import java.util.*;

/** Session-only signed changes; inventory and sack deltas settle together before display. */
final class ItemChangeFeedState {
    record Row(String id,long amount,long appearedAt,long refreshedAt) {}
    private record Pending(long amount,long since) {}
    private Map<String,Long> previous=Map.of();
    private final Map<String,Pending> pending=new LinkedHashMap<>();
    private final List<Row> rows=new ArrayList<>();
    private boolean baselined;
    void baseline(Map<String,Long> current) {previous=Map.copyOf(current);pending.clear();baselined=true;}
    void inventory(Map<String,Long> current,long now) {
        if(!baselined) {baseline(current);return;}
        current.forEach((id,count)->change(id,count-previous.getOrDefault(id,0L),now));
        previous.forEach((id,count)->{if(!current.containsKey(id))change(id,-count,now);});
        previous=Map.copyOf(current);
    }
    void change(String id,long amount,long now) {
        if(!baselined || amount==0 || id.isBlank())return;
        var old=pending.get(id);
        long sum=amount+(old==null?0:old.amount());
        if(sum==0)pending.remove(id);
        else pending.put(id,new Pending(sum,old==null?now:old.since()));
    }
    void tick(long now,long lifetime,int maximum,boolean gains,boolean losses) {
        rows.removeIf(row->now-row.refreshedAt()>=lifetime);
        var it=pending.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();var p=entry.getValue();
            if(now-p.since()<750)continue;
            it.remove();
            if(p.amount()>0?!gains:!losses)continue;
            Row old=null;
            for(var row:rows)if(row.id().equals(entry.getKey()) && Long.signum(row.amount())==Long.signum(p.amount())){old=row;break;}
            if(old!=null)rows.remove(old);
            rows.add(0,new Row(entry.getKey(),p.amount()+(old==null?0:old.amount()),old==null?now:old.appearedAt(),now));
        }
        while(rows.size()>maximum)rows.removeLast();
    }
    List<Row> rows() {return List.copyOf(rows);}
    void clear() {previous=Map.of();pending.clear();rows.clear();baselined=false;}
    static float opacity(Row row,long now,long lifetime) {
        return Math.clamp(Math.min((now-row.appearedAt())/250f,(lifetime-(now-row.refreshedAt()))/400f),0f,1f);
    }
}
