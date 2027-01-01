package dev.uns.client;

import com.google.gson.*;
import java.util.Map;
import java.util.UUID;

final class ForgeSyncPayloadTest {
    private static int checks;
    private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    public static void main(String[] args){
        var account=UUID.fromString("00000000-0000-0000-0000-000000000001");
        var profile=UUID.fromString("00000000-0000-0000-0000-000000000002");
        var oldSlots=JsonParser.parseString("[{\"slot\":1,\"itemId\":\"MITHRIL\",\"finishAt\":60000}]").getAsJsonArray();
        var meta=JsonParser.parseString("{\"owned\":{\"MITHRIL\":10},\"materialsSyncedAt\":1000}").getAsJsonObject();
        var first=ForgeSyncPayload.create(account,profile,"Apple",oldSlots,meta,1000);
        var next=ForgeSyncPayload.create(account,profile,"Apple",new JsonArray(),meta,6000);
        check(next.getAsJsonArray("slots").isEmpty(),"collected Forge slots replace old slots");
        check(next.get("syncedAt").getAsLong()==6000,"each real collection uses its current timestamp");
        check(first.getAsJsonArray("slots").size()==1,"payload construction cannot mutate an in-flight snapshot");
        meta.getAsJsonObject("owned").addProperty("MITHRIL",2);
        check(first.getAsJsonObject("owned").get("MITHRIL").getAsInt()==10,"metadata is copied for in-flight requests");
        var same=first.deepCopy();same.addProperty("syncedAt",7000);same.addProperty("materialsSyncedAt",7000);
        check(ForgeSyncPayload.fingerprint(first).equals(ForgeSyncPayload.fingerprint(same)),"timestamps alone do not trigger continuous uploads");
        same.getAsJsonObject("owned").addProperty("MITHRIL",9);
        check(!ForgeSyncPayload.fingerprint(first).equals(ForgeSyncPayload.fingerprint(same)),"changed materials are not suppressed");
        check(ForgeSyncPayload.quickPerk(Map.of("Mining Speed",1,"Quick Forge",20))==20,"API display-name key finds Quick Forge");
        check(ForgeSyncPayload.quickPerk(Map.of("quick_forge",2))==2,"legacy perk key remains supported");
        check(ForgeSyncPayload.quickPerk(Map.of("Mining Fortune",1))==null,"missing perk stays unknown");
        var quick=ForgeSyncPayload.quickForge(20,true,false,2);
        check(quick.get("known").getAsBoolean() && quick.get("enabled").getAsBoolean() && quick.get("reduction").getAsDouble()==.3 && quick.get("loadout").getAsInt()==2,"active max perk and loadout preserved");
        quick=ForgeSyncPayload.quickForge(20,true,true,3);
        check(!quick.get("enabled").getAsBoolean() && quick.get("reduction").getAsDouble()==0,"disabled perk gives no reduction");
        quick=ForgeSyncPayload.quickForge(-1,false,false,0);
        check(!quick.get("known").getAsBoolean() && quick.get("level").getAsInt()==0,"unknown state clears stale known perks");
        check(ForgeSyncPayload.quickForge(1,true,false,1).get("reduction").getAsDouble()==.10500000000000001,"level-one reduction");
        var receipt=JsonParser.parseString("{\"ok\":true,\"accepted\":true,\"profileId\":\"00000000000000000000000000000002\",\"syncedAt\":6000}").getAsJsonObject();
        check(ForgeSyncPayload.receipt(receipt,next)==ForgeSyncPayload.Receipt.ACCEPTED,"matching server receipt confirms a stored upload");
        receipt.addProperty("syncedAt",1000);check(ForgeSyncPayload.receipt(receipt,next)==ForgeSyncPayload.Receipt.REJECTED,"stale server receipt cannot claim success");
        receipt.addProperty("syncedAt",6000);receipt.addProperty("profileId","00000000000000000000000000000003");
        check(ForgeSyncPayload.receipt(receipt,next)==ForgeSyncPayload.Receipt.REJECTED,"another profile cannot confirm this upload");
        check(ForgeSyncPayload.receipt(JsonParser.parseString("{\"ok\":true}").getAsJsonObject(),next)==ForgeSyncPayload.Receipt.UNVERIFIED,"old relay cannot claim verified success");
        check(ForgeSyncPayload.receipt(new JsonObject(),next)==ForgeSyncPayload.Receipt.REJECTED,"malformed receipts rejected");
        check(!next.has("quickForge"),"replacement metadata never retains an absent old perk");
        var known=JsonParser.parseString("{\"SKILL_MINING\":1000,\"SKILL_FARMING\":2000,\"SKILL_FISHING\":3000}").getAsJsonObject();
        var refreshed=ForgeSyncPayload.skillExperience(known,Map.of("SKILL_MINING",1500f,"SKILL_HUNTING",99d));
        check(refreshed.get("SKILL_MINING").getAsDouble()==1500,"fresh observed skill XP replaces the cached total");
        check(refreshed.get("SKILL_FARMING").getAsDouble()==2000 && refreshed.get("SKILL_FISHING").getAsDouble()==3000,"a partial skill menu cannot erase unvisited skills");
        check(refreshed.get("SKILL_HUNTING").getAsDouble()==99,"newly observed skills are included");
        check(known.get("SKILL_MINING").getAsDouble()==1000,"merging skills never mutates the saved or in-flight snapshot");
        check(ForgeSyncPayload.skillExperience(null,Map.of()).isEmpty(),"unknown skills stay unknown rather than fabricated level zero");
        var invalid=JsonParser.parseString("{\"BAD_KEY\":12,\"SKILL_MINING\":-1,\"SKILL_COMBAT\":\"oops\"}").getAsJsonObject();
        check(ForgeSyncPayload.skillExperience(invalid,Map.of("SKILL_FISHING",Double.NaN,"SKILL_ALCHEMY",Double.POSITIVE_INFINITY)).isEmpty(),"invalid cached and non-finite current skill values are omitted");
        var before=ForgeSyncPayload.create(account,profile,"Apple",oldSlots,JsonParser.parseString("{\"experience\":{\"SKILL_MINING\":1000}}").getAsJsonObject(),1000);
        var after=ForgeSyncPayload.create(account,profile,"Apple",oldSlots,JsonParser.parseString("{\"experience\":{\"SKILL_MINING\":1500}}").getAsJsonObject(),301000);
        check(!ForgeSyncPayload.fingerprint(before).equals(ForgeSyncPayload.fingerprint(after)),"skill changes are represented even when all Forge slots are unchanged");
        System.out.println("Forge sync payload: "+checks+" checks passed.");
    }
}
