package dev.uns.client;

import java.util.*;

/** One toast per item; counts are ready-slot totals, not repeated reminder increments. */
final class ForgeToastQueue<T> {
    static final class Toast<T> {
        final String key;final long started;
        int count;long expires;T item;
        Toast(String key,int count,T item,long now,long duration) {
            this.key=key;this.count=count;this.item=item;started=now;expires=now+duration;
        }
    }
    private final Map<String,Toast<T>> items=new LinkedHashMap<>();
    void show(String key,int count,T item,long now,long duration) {
        prune(now);
        Toast<T> toast=items.get(key);
        if(toast==null) items.put(key,new Toast<>(key,count,item,now,duration));
        else {toast.count=count;toast.item=item;toast.expires=now+duration;}
    }
    void retainCounts(Map<String,Integer> counts) {
        items.entrySet().removeIf(e->!counts.containsKey(e.getKey()));
        for(var toast:items.values()) toast.count=counts.get(toast.key);
    }
    List<Toast<T>> visible(long now) {prune(now);return List.copyOf(items.values());}
    void clear() {items.clear();}
    private void prune(long now) {items.values().removeIf(t->now>=t.expires);}
}
