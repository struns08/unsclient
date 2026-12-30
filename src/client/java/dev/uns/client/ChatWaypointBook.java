package dev.uns.client;

import java.util.*;

/** All lifetimes are monotonic. Clicking an offer starts the 60-second timer. */
final class ChatWaypointBook {
    static final long LIFETIME=60000,OFFER_LIFETIME=300000;
    record Offer(ChatWaypointRules.Coordinates coords,long created) {}
    record Waypoint(String id,ChatWaypointRules.Coordinates coords,long expires) {}
    private final Map<String,Offer> offers=new LinkedHashMap<>();
    private final Map<String,Waypoint> active=new LinkedHashMap<>();
    private long sequence;
    String offer(ChatWaypointRules.Coordinates coords,long now) {
        expire(now);
        for(var entry:offers.entrySet()) if(entry.getValue().coords.equals(coords)) {
            entry.setValue(new Offer(coords,now));return entry.getKey();
        }
        if(offers.size()>=128) offers.remove(offers.keySet().iterator().next());
        String id=Long.toString(++sequence);offers.put(id,new Offer(coords,now));return id;
    }
    boolean show(String id,long now) {
        expire(now);Offer offer=offers.get(id);if(offer==null) return false;
        active.values().removeIf(point->point.coords.equals(offer.coords));
        if(active.size()>=16) active.remove(active.keySet().iterator().next());
        active.put(id,new Waypoint(id,offer.coords,now+LIFETIME));return true;
    }
    List<Waypoint> snapshot(long now) {expire(now);return List.copyOf(active.values());}
    boolean remove(String id) {return active.remove(id)!=null;}
    int clearActive() {int count=active.size();active.clear();return count;}
    void clearWorld() {active.clear();offers.clear();} // Sequence stays unique across worlds.
    private void expire(long now) {
        active.values().removeIf(point->now>=point.expires);
        offers.values().removeIf(offer->now-offer.created>=OFFER_LIFETIME);
    }
}
