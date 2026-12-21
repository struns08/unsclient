package dev.uns.client;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import tech.thatgravyboat.skyblockapi.api.profile.party.PartyAPI;

/** Match the complete Hypixel channel line. Only locally saved commands can run. */
final class PartyAssist {
    static final int LIMIT=64;
    private static final Pattern PARTY=Pattern.compile(
        "^Party\\s*>\\s*(?:\\[[A-Za-z0-9_+ -]{1,24}\\]\\s*)?([A-Za-z0-9_]{1,16})\\s*:\\s*(\\S.*)$");
    private static final Map<Integer,Pending> pending=new HashMap<>();
    private record Pending(Rule rule,LocalPlayer player,String sender,boolean knownParty,long due) {}
    record Rule(String trigger,String command,boolean enabled) {
        boolean valid() {
            return !trigger.isBlank() && command.matches("/[A-Za-z0-9_:-]+(?: [^\\p{Cntrl}]+)?")
                && command.length()<=256;
        }
    }

    static int count() { return UnsClient.STATS.option("partyRuleCount",1,LIMIT+1); }
    static String key(int i) { return "partyRule."+i+"."; }
    static Rule rule(int i) {
        String key=key(i);
        return new Rule(UnsClient.STATS.textOption(key+"trigger",i==0?"!warp":"").strip(),
            UnsClient.STATS.textOption(key+"command",i==0?"/p warp":"").strip(),
            UnsClient.STATS.flag(key+"enabled",i==0));
    }
    private static void write(int i,Rule r) {
        pending.remove(i);
        String key=key(i);
        UnsClient.STATS.setTextOption(key+"trigger",r.trigger);
        UnsClient.STATS.setTextOption(key+"command",r.command);
        UnsClient.STATS.setFlag(key+"enabled",r.enabled);
    }
    static void toggle(int i) {
        Rule r=rule(i);
        write(i,new Rule(r.trigger,r.command,!r.enabled && r.valid()));
    }
    static void add() {
        int size=count();
        if(size>=LIMIT) return;
        write(size,new Rule("","",false));
        UnsClient.STATS.setOption("partyRuleCount",size+1);
    }
    static void move(int from,int to) {
        if(from<0 || to<0 || from>=count() || to>=count()) return;
        Rule source=rule(from);
        write(from,rule(to));
        write(to,source);
    }
    static void remove(int index) {
        int size=count();
        if(index<0 || index>=size) return;
        for(int i=index;i<size-1;i++) write(i,rule(i+1));
        write(size-1,new Rule("","",false));
        UnsClient.STATS.setOption("partyRuleCount",size-1);
    }
    static void reset() {
        cancel();
        for(int i=1;i<count();i++) write(i,new Rule("","",false));
        write(0,new Rule("!warp","/p warp",true));
        UnsClient.STATS.setOption("partyRuleCount",1);
        UnsClient.STATS.setFlag("partyAssist",false);
    }
    static void cancel() { pending.clear(); }

    private static boolean active(Minecraft client) {
        var server=client.getCurrentServer();
        return UnsClient.STATS.flag("partyAssist",false) && client.player!=null
            && client.getConnection()!=null && server!=null && UnsClient.isHypixelAddress(server.ip);
    }

    private static boolean member(String name) {
        // A server-formatted Party line can arrive before the roster or names have synced.
        var party=PartyAPI.INSTANCE;
        var members=party.getMembers();
        if(!party.getInParty() || members.isEmpty()) return true;
        if(party.getLeader()!=null && name.equalsIgnoreCase(party.getLeader().getName())) return true;
        return members.stream().anyMatch(m->m.getName()==null || m.getName().isBlank() || name.equalsIgnoreCase(m.getName()));
    }

    static void gameMessage(String raw) {
        Minecraft client=Minecraft.getInstance();
        if(!active(client)) return;
        var match=PARTY.matcher(raw.replaceAll("§.","").strip());
        if(!match.matches()) return;
        String sender=match.group(1),text=match.group(2).strip();
        if(sender.equalsIgnoreCase(client.player.getGameProfile().name()) || !member(sender)) return;
        for(int i=0;i<count();i++) {
            Rule rule=rule(i);
            if(!rule.enabled || !text.equalsIgnoreCase(rule.trigger) || !rule.valid()) continue;
            pending.putIfAbsent(i,new Pending(rule,client.player,sender,PartyAPI.INSTANCE.getInParty(),
                System.nanoTime()+1_000_000_000L));
            break;
        }
    }

    static void tick(Minecraft client) {
        if(pending.isEmpty()) return;
        if(!active(client)) {cancel();return;}
        long now=System.nanoTime();
        var entries=pending.entrySet().iterator();
        while(entries.hasNext()) {
            var entry=entries.next();
            Pending item=entry.getValue();
            int i=entry.getKey();
            if(item.player!=client.player || item.knownParty && !PartyAPI.INSTANCE.getInParty()
                || i>=count() || !item.rule.equals(rule(i))) {
                entries.remove();
                continue;
            }
            if(now<item.due) continue;
            entries.remove();
            if(now-item.due<4_000_000_000L && member(item.sender))
                client.getConnection().sendCommand(item.rule.command.substring(1));
        }
    }

    private PartyAssist() {}
}
