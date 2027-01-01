package dev.uns.client;

import com.google.gson.*;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Snapshot replacement and receipt rules shared by manual and automatic uploads. */
final class ForgeSyncPayload {
    enum Receipt { ACCEPTED, UNVERIFIED, REJECTED }
    static JsonObject create(UUID account,UUID profile,String name,JsonArray slots,JsonObject metadata,long now){
        var value=new JsonObject();value.addProperty("version",1);value.addProperty("uuid",account.toString());
        value.addProperty("profileId",profile.toString().replace("-",""));value.addProperty("profileName",name==null?"SkyBlock":name);
        value.add("slots",slots.deepCopy());
        for(var entry:metadata.entrySet())value.add(entry.getKey(),entry.getValue().deepCopy());
        value.addProperty("syncedAt",now);return value;
    }
    static String fingerprint(JsonObject value){
        var content=value.deepCopy();content.remove("syncedAt");content.remove("materialsSyncedAt");return content.toString();
    }
    static JsonObject skillExperience(JsonObject previous,Map<String,? extends Number> current){
        var skills=new JsonObject();
        if(previous!=null)for(var entry:previous.entrySet())try{
            double value=entry.getValue().getAsDouble();
            if(entry.getKey().matches("SKILL_[A-Z_]{1,30}") && Double.isFinite(value) && value>=0 && value<=9_000_000_000_000d)
                skills.addProperty(entry.getKey(),value);
        }catch(RuntimeException ignored){}
        current.forEach((skill,xp)->{
            if(xp!=null && skill.matches("SKILL_[A-Z_]{1,30}") && Double.isFinite(xp.doubleValue()) && xp.doubleValue()>=0 && xp.doubleValue()<=9_000_000_000_000d)
                skills.addProperty(skill,xp.doubleValue());
        });
        return skills;
    }
    static String perkKey(String name){return name.replaceAll("§.","").replaceAll("[^A-Za-z0-9]","").toLowerCase(Locale.ROOT);}
    static <T> T quickPerk(Map<String,T> perks){
        return perks.entrySet().stream().filter(e->perkKey(e.getKey()).equals("quickforge")).map(Map.Entry::getValue).findFirst().orElse(null);
    }
    static JsonObject quickForge(int level,boolean unlocked,boolean disabled,int loadout){
        var result=new JsonObject();boolean known=level>=0 && level<=20,enabled=known && unlocked && !disabled && level>0;
        result.addProperty("known",known);result.addProperty("level",known?level:0);result.addProperty("enabled",enabled);
        result.addProperty("reduction",!enabled?0:level==20?.3:.1+level*.005);result.addProperty("loadout",Math.max(0,loadout));return result;
    }
    static Receipt receipt(JsonObject reply,JsonObject uploaded){
        try{
            if(!reply.has("ok") || !reply.get("ok").getAsBoolean())return Receipt.REJECTED;
            if(!reply.has("accepted"))return Receipt.UNVERIFIED;
            if(!reply.get("accepted").getAsBoolean())return Receipt.REJECTED;
            String expected=uploaded.get("profileId").getAsString().replace("-","");
            return reply.get("profileId").getAsString().replace("-","").equalsIgnoreCase(expected)
                && reply.get("syncedAt").getAsLong()==uploaded.get("syncedAt").getAsLong()?Receipt.ACCEPTED:Receipt.REJECTED;
        }catch(RuntimeException invalid){return Receipt.REJECTED;}
    }
    private ForgeSyncPayload(){}
}
