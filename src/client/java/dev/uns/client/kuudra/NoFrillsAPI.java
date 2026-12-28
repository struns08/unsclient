package dev.uns.client.kuudra;

import dev.uns.client.UnsClient;
import java.util.*;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.Pricing;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;

/** Reuses UNS's existing synced price data; never connects to NoFrills' private API. */
public final class NoFrillsAPI {
    public record BazaarPrice(double buy,double sell) {public static final BazaarPrice ZERO=new BazaarPrice(0,0);}
    private static boolean market() {return UnsClient.STATS.flag("kuudra.marketPrices",false);}
    public static final Map<String,BazaarPrice> bazaarPricing=new AbstractMap<>() {
        public Set<Entry<String,BazaarPrice>> entrySet() {return Set.of();}
        public BazaarPrice get(Object key) {
            if(!(key instanceof String id) || id.isBlank()) return null;
            if(!market()) {Float npc=ItemData.INSTANCE.getNpcSellPrice(id);return npc==null?null:new BazaarPrice(npc,npc);}
            var p=BazaarAPI.INSTANCE.getProduct(id);return p==null?null:new BazaarPrice(p.getBuyPrice(),p.getSellPrice());
        }
        public boolean containsKey(Object key) {return get(key)!=null;}
    };
    public static final Map<String,Double> auctionPricing=new AbstractMap<>() {
        public Set<Entry<String,Double>> entrySet() {return Set.of();}
        public Double get(Object key) {if(!market() || !(key instanceof String id) || BazaarAPI.INSTANCE.getProduct(id)!=null) return null;double p=Pricing.INSTANCE.getPrice(id);return p>0?p:null;}
        public boolean containsKey(Object key) {return get(key)!=null;}
    };
}
