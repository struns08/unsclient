package dev.uns.client;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;
import tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeAPI;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;

/** Independent, explicitly paired phone sync; never enables remote pranks. */
final class ForgeRelaySync {
    private static final String BASE="https://relay.struns.top/forge/";
    private static final long UPLOAD_INTERVAL=300_000L;
    private static final class Network {static final HttpClient HTTP=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();}
    private static long scanAt,stableAt,lastUpload,retryAt;
    private static UUID profile,account;
    private static boolean observed,busy;
    private static String candidate="",sent="";
    private static JsonObject snapshot,metadata;
    private static Object world;
    private static net.minecraft.client.gui.screens.Screen lastScreen;
    private static boolean forgeMenuOpen,hotmMenuOpen,forceRequested;
    private static final ForgeCloseSyncTimer closeSync=new ForgeCloseSyncTimer();
    record Device(String id,String name,String platform,long pairedAt,long lastSeenAt) {}
    private static java.util.List<Device> devices=java.util.List.of();
    private static UUID uiOwner;
    private static String statusText="Not checked yet",pairingCode="";
    private static long codeExpiresAt,nextStatusAt,statusUploadAt;
    private static boolean statusBusy,actionBusy;
    private static int revision;
    static int revision(){return revision;}
    static String status(){return statusText;}
    static java.util.List<Device> devices(){return devices;}
    static String pairingCode(){return System.currentTimeMillis()<codeExpiresAt?pairingCode:"";}
    static long pairingExpiresAt(){return codeExpiresAt;}
    static long lastUploadAt(){return Math.max(lastUpload,statusUploadAt);}
    static boolean enabled(){var player=Minecraft.getInstance().player;return player!=null && UnsClient.STATS.flag(enabledKey(player.getUUID()),false);}
    private static String clean(String value){String cleaned=value.replaceAll("[\\p{Cntrl}§]","").strip();return cleaned.substring(0,Math.min(80,cleaned.length()));}
    private static long time(JsonObject value,String name){var element=value.get(name);return element==null || element.isJsonNull()?0:element.getAsLong();}
    static void refreshStatus(boolean force){
        var client=Minecraft.getInstance();if(client.player==null)return;UUID owner=client.player.getUUID();
        if(!owner.equals(uiOwner)){uiOwner=owner;devices=java.util.List.of();pairingCode="";codeExpiresAt=statusUploadAt=nextStatusAt=0;statusText="Checking account...";revision++;}
        long now=System.currentTimeMillis();if(statusBusy || !force && now<nextStatusAt)return;
        var preset=LtrBundledAccounts.forPlayer(client.player.getGameProfile().name());if(preset==null){statusText="This account is not configured on the relay.";nextStatusAt=now+30000;revision++;return;}
        statusBusy=true;nextStatusAt=now+5000;
        request("status",preset,"{}").whenComplete((response,error)->client.execute(()->{
            statusBusy=false;if(client.player==null || !owner.equals(client.player.getUUID()) || !owner.equals(uiOwner))return;
            if(error!=null || response.statusCode()!=200){statusText="Relay unavailable, or its server files need updating.";revision++;return;}
            try{
                var value=JsonParser.parseString(response.body()).getAsJsonObject();var result=new java.util.ArrayList<Device>();
                for(var element:value.getAsJsonArray("devices")){
                    var d=element.getAsJsonObject();result.add(new Device(clean(d.get("id").getAsString()),clean(d.get("deviceName").getAsString()),clean(d.get("platform").getAsString()),time(d,"pairedAt"),time(d,"lastSeenAt")));
                }
                devices=java.util.List.copyOf(result);statusUploadAt=time(value,"lastReceivedAt");
                if(!pairingCode.isEmpty() && devices.stream().anyMatch(device->device.pairedAt()>=codeExpiresAt-600000)){pairingCode="";codeExpiresAt=0;}
                statusText=devices.isEmpty()?"No phones paired.":devices.size()+" paired device"+(devices.size()==1?"":"s")+" · Connected";revision++;
            }catch(RuntimeException invalid){statusText="Unexpected pairing status. Update the relay server files.";revision++;}
        }));
    }
    static int forceSync(){
        var client=Minecraft.getInstance();if(client.player==null)return 1;
        if(!enabled()){statusText="Pair a phone first to enable Forge App sync.";revision++;return 1;}
        if(snapshot==null && !observed || !client.player.getUUID().equals(account) || !java.util.Objects.equals(profile,ProfileAPI.INSTANCE.getProfileUuid())){statusText="Open the Forge once on this profile, then try Force sync.";revision++;return 1;}
        forceRequested=true;scanAt=retryAt=0;
        statusText=busy?"Fresh sync queued after the current upload.":"Collecting current Forge, skills, materials and HotM data...";revision++;return 1;
    }
    static void unpairDevice(String id){
        var client=Minecraft.getInstance();if(client.player==null || actionBusy)return;
        UUID owner=client.player.getUUID();var preset=LtrBundledAccounts.forPlayer(client.player.getGameProfile().name());if(preset==null)return;
        var body=new JsonObject();body.addProperty("id",id);actionBusy=true;
        request("unpair",preset,body.toString()).whenComplete((response,error)->client.execute(()->{
            actionBusy=false;if(client.player==null || !owner.equals(client.player.getUUID()))return;
            if(error!=null || response.statusCode()!=200){statusText="Could not unpair the phone. Please retry.";revision++;return;}
            devices=devices.stream().filter(device->!device.id().equals(id)).toList();statusText="Phone unpaired.";revision++;refreshStatus(true);
        }));
    }
    static void init(){ClientTickEvents.END_CLIENT_TICK.register(ForgeRelaySync::tick);}
    private static String enabledKey(UUID owner){return "forgeRelaySync."+owner;}
    private static void notice(String value){var client=Minecraft.getInstance();if(client.player!=null)client.gui.hud.getChat().addClientSystemMessage(ChatMessages.message(value));}
    static int pair(){
        var client=Minecraft.getInstance();if(client.player==null)return 1;
        if(actionBusy)return 1;
        UUID owner=client.player.getUUID();var preset=LtrBundledAccounts.forPlayer(client.player.getGameProfile().name());
        if(preset==null){notice("This account is not configured on the relay.");return 1;}
        actionBusy=true;statusText="Requesting a one-time pairing code...";revision++;
        notice("Requesting a one-time phone pairing code...");
        request("link",preset,"{}").whenComplete((response,error)->client.execute(()->{
            actionBusy=false;
            if(client.player==null || !owner.equals(client.player.getUUID()))return;
            if(error!=null || response.statusCode()!=200){statusText="Forge relay unavailable. Check the updated server is running.";revision++;notice("Forge relay is unavailable or needs the updated server files. Try /uns forge re-pair after updating it.");return;}
            try{
                String code=JsonParser.parseString(response.body()).getAsJsonObject().get("code").getAsString();
                if(!code.matches("[A-F0-9]{5}-[A-F0-9]{5}"))throw new IllegalArgumentException();
                uiOwner=owner;pairingCode=code;codeExpiresAt=time(JsonParser.parseString(response.body()).getAsJsonObject(),"expiresAt");statusText="Enter this one-time code in the phone app.";revision++;
                UnsClient.STATS.setFlag(enabledKey(owner),true);UnsClient.STATS.save();
                sent="";lastUpload=retryAt=0;
                client.gui.hud.getChat().addClientSystemMessage(ChatMessages.message("Phone pairing code: ").append(Component.literal(code).withStyle(s->s.withColor(0x55ffff).withBold(true).withClickEvent(new ClickEvent.CopyToClipboard(code)))));
                notice("Click to copy. Use it once in the app within 10 minutes. Open the Forge to sync. /uns forge unlink revokes all paired phones.");
            }catch(RuntimeException invalid){statusText="Unexpected relay response. Update the relay server files.";revision++;notice("Unexpected relay response. Check that the relay server was updated.");}
        }));return 1;
    }
    static int unlink(){
        var client=Minecraft.getInstance();if(client.player==null)return 1;
        if(actionBusy)return 1;
        UUID owner=client.player.getUUID();var preset=LtrBundledAccounts.forPlayer(client.player.getGameProfile().name());
        if(preset==null){notice("This account is not configured on the relay.");return 1;}
        actionBusy=true;
        request("unlink",preset,"{}").whenComplete((response,error)->client.execute(()->{
            actionBusy=false;
            if(client.player==null || !owner.equals(client.player.getUUID()))return;
            if(error!=null || response.statusCode()!=200){statusText="Could not unpair phones. Check the relay and retry.";revision++;notice("Could not revoke phone pairing. Try /uns forge unlink again when the relay is available.");return;}
            UnsClient.STATS.setFlag(enabledKey(owner),false);UnsClient.STATS.save();devices=java.util.List.of();pairingCode="";codeExpiresAt=0;statusText="All phones unpaired. Sync is off.";revision++;notice("Forge relay sync stopped and all phone pairings revoked.");
        }));return 1;
    }
    private static java.util.concurrent.CompletableFuture<HttpResponse<String>> request(String route,LtrBundledAccounts.Account preset,String body){
        var request=HttpRequest.newBuilder(URI.create(BASE+route)).timeout(Duration.ofSeconds(20))
            .header("Content-Type","application/json").header("X-Forge-User",preset.username()).header("Authorization","Bearer "+preset.token())
            .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return Network.HTTP.sendAsync(request,HttpResponse.BodyHandlers.ofString());
    }
    private static void reset(){profile=account=null;world=null;observed=false;snapshot=metadata=null;candidate=sent="";scanAt=stableAt=lastUpload=retryAt=0;lastScreen=null;forgeMenuOpen=hotmMenuOpen=forceRequested=false;closeSync.clear();}
    private static JsonObject collectMetadata(Minecraft client,long now){
        var result=new JsonObject();var counts=new java.util.TreeMap<String,Long>();var sources=new java.util.TreeSet<String>();
        var entries=new java.util.ArrayList<>(ItemSearchData.collect(client,true));CraftHelper.useOpenStorage(entries);
        ItemSearchData.add(entries,client.player.containerMenu.getCarried(),ItemSearchData.Source.INVENTORY,"Cursor",null);
        sources.add("Inventory");
        for(var entry:entries){
            if(entry.source()==ItemSearchData.Source.FORGE || entry.source()==ItemSearchData.Source.MUSEUM || entry.source()==ItemSearchData.Source.RIFT || entry.source()==ItemSearchData.Source.SACKS)continue;
            String id=SackValues.id(entry.stack()).replace('-',':');
            if(id.isBlank() || entry.count()<=0)continue;
            counts.merge(id,Math.min(entry.count(),9_000_000_000_000L),(a,b)->Math.min(9_000_000_000_000L,a+b));sources.add(entry.source().label);
        }
        tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI.INSTANCE.getSackItems().forEach((id,count)->{
            if(count!=null && count>0){counts.merge(id,Math.min(count.longValue(),9_000_000_000_000L),(a,b)->Math.min(9_000_000_000_000L,a+b));sources.add("Sacks");}
        });
        var owned=new JsonObject();counts.forEach(owned::addProperty);result.add("owned",owned);
        var names=new JsonArray();sources.forEach(names::add);result.add("sources",names);result.addProperty("materialsSyncedAt",now);
        var experience=new java.util.TreeMap<String,Number>();
        tech.thatgravyboat.skyblockapi.api.profile.skillxp.SkillExpAPI.INSTANCE.getSkills().forEach((skill,xp)->{
            if(xp!=null && Float.isFinite(xp) && xp>=0)experience.put("SKILL_"+skill.name(),xp);
        });
        // A partial menu/initial profile sync must not erase other previously observed skills.
        result.add("experience",ForgeSyncPayload.skillExperience(snapshot==null?null:snapshot.getAsJsonObject("experience"),experience));
        if(ProfileAPI.INSTANCE.isLoaded())result.addProperty("skyblockXP",ProfileAPI.INSTANCE.getSbLevel()*100d+ProfileAPI.INSTANCE.getSbLevelProgress());
        else if(snapshot!=null && snapshot.has("skyblockXP"))result.add("skyblockXP",snapshot.get("skyblockXP").deepCopy());
        var loadout=tech.thatgravyboat.skyblockapi.api.data.stored.HotmStorage.INSTANCE.getCurrentLoadout();
        var quick=ForgeSyncPayload.quickPerk(tech.thatgravyboat.skyblockapi.api.profile.hotm.HotmAPI.INSTANCE.getPerks());
        result.add("quickForge",quick==null?ForgeSyncPayload.quickForge(-1,false,false,loadout==null?0:loadout.getIndex())
            :ForgeSyncPayload.quickForge(quick.getLevel(),quick.getUnlocked(),quick.getDisabled(),loadout==null?0:loadout.getIndex()));
        return result;
    }
    private static void tick(Minecraft client){
        long now=System.currentTimeMillis();
        var screen=client.gui.screen();
        if(screen!=lastScreen){
            lastScreen=screen;forgeMenuOpen=hotmMenuOpen=false;
            if(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>){
                String title=screen.getTitle().getString().replaceAll("§.","").strip();
                forgeMenuOpen=title.equals("The Forge") || title.equals("Forge");
                hotmMenuOpen=title.equals("Heart of the Mountain") || title.startsWith("Heart of the Mountain ");
            }
        }
        // Includes Skills, storage, inventory and client settings. Moving between submenus
        // is still one visit; only returning to the game begins the five-second countdown.
        closeSync.update(screen!=null,now);
        if(forgeMenuOpen && world==client.level && account!=null && client.player!=null && account.equals(client.player.getUUID()))observed=true;
        if(now<scanAt && !((closeSync.due(now) || forceRequested) && !busy))return;scanAt=now+1000;
        if(client.player==null || !SkyblockContext.onSkyblock(client)){if(account!=null)reset();return;}
        UUID owner=client.player.getUUID(),current=ProfileAPI.INSTANCE.getProfileUuid();
        if(current==null)return;
        if(!owner.equals(account) || !current.equals(profile)){
            reset();account=owner;profile=current;scanAt=now+1000;
            try{
                var cached=JsonParser.parseString(UnsClient.STATS.textOption("forgeRelaySnapshot."+owner+"."+current,"null"));
                if(cached.isJsonObject()){
                    var saved=cached.getAsJsonObject();
                    if(saved.get("uuid").getAsString().equals(owner.toString()) && saved.get("profileId").getAsString().equals(current.toString().replace("-",""))){
                        snapshot=saved;candidate=ForgeSyncPayload.fingerprint(saved);
                    }
                }
            }catch(RuntimeException ignored){}
        }
        if(world!=client.level){world=client.level;observed=false;lastScreen=null;forgeMenuOpen=hotmMenuOpen=forceRequested=false;closeSync.clear();}
        if(!UnsClient.STATS.flag(enabledKey(owner),false)){closeSync.clear();forceRequested=false;return;}
        var preset=LtrBundledAccounts.forPlayer(client.player.getGameProfile().name());if(preset==null)return;
        if(forgeMenuOpen)observed=true;
        if(!observed && snapshot==null && ForgeAlerts.hasSyncedData())observed=true;
        if(!observed && snapshot==null)return; // Never manufacture an empty Forge when no Forge data is known.
        if(busy)return;
        boolean periodic=lastUpload>0 && now-lastUpload>=UPLOAD_INTERVAL;
        boolean forced=closeSync.due(now) || forceRequested || periodic;
        if(!forceRequested && now<retryAt)return;
        var slots=new JsonArray();
        if(!observed)slots=snapshot.getAsJsonArray("slots").deepCopy();
        else for(var entry:ForgeAPI.INSTANCE.getForgeSlots().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).toList()){
            if(entry.getKey()<1 || entry.getKey()>7)continue;
            var stack=ForgeAlerts.forgeItemStack(entry.getValue());String id;
            try{
                String wrapped=(String)entry.getValue().getClass().getMethod("getSkyBlockId-EnzYQXU").invoke(entry.getValue());
                id=(String)tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId.class.getMethod("getSkyblockId-impl",String.class).invoke(null,wrapped);
            }catch(ReflectiveOperationException failure){statusText="Cannot read current Forge slots. No upload was sent.";revision++;retryAt=now+30000;forceRequested=false;closeSync.submitted(now);return;}
            var slot=new JsonObject();slot.addProperty("slot",entry.getKey());slot.addProperty("itemId",id);
            slot.addProperty("name",stack.isEmpty()?id.replace('_',' '):stack.getHoverName().getString().replaceAll("§.",""));
            slot.addProperty("finishAt",entry.getValue().getExpiryTime().toEpochMilliseconds());slots.add(slot);
        }
        boolean metadataFresh=metadata==null;
        if(metadataFresh)metadata=collectMetadata(client,now);
        var wire=ForgeSyncPayload.create(owner,current,ProfileAPI.INSTANCE.getProfileName(),slots,metadata,now);
        String fingerprint=ForgeSyncPayload.fingerprint(wire);
        if(!fingerprint.equals(candidate)){candidate=fingerprint;stableAt=now;if(!forced)return;}
        if(!forced && now-stableAt<2500)return;
        if(!forced && fingerprint.equals(sent) && now-lastUpload<UPLOAD_INTERVAL)return;
        // Every actual upload reads current metadata and slots, rather than relabelling a cached payload as fresh.
        if(!metadataFresh)metadata=collectMetadata(client,now);
        snapshot=ForgeSyncPayload.create(owner,current,ProfileAPI.INSTANCE.getProfileName(),slots,metadata,now);
        fingerprint=ForgeSyncPayload.fingerprint(snapshot);candidate=fingerprint;
        UnsClient.STATS.setTextOption("forgeRelaySnapshot."+owner+"."+current,snapshot.toString());UnsClient.STATS.save();
        closeSync.submitted(now);forceRequested=false;
        statusText="Uploading current Forge, skills, materials and HotM data...";revision++;
        publish(client,preset,snapshot.toString(),fingerprint,owner,current);
    }
    private static void publish(Minecraft client,LtrBundledAccounts.Account preset,String payload,String uploaded,UUID uploadingAccount,UUID uploadingProfile){
        busy=true;
        request("publish",preset,payload).whenComplete((response,error)->client.execute(()->{
            busy=false;if(!uploadingAccount.equals(account) || !uploadingProfile.equals(profile))return;
            ForgeSyncPayload.Receipt receipt=ForgeSyncPayload.Receipt.REJECTED;
            if(error==null && response.statusCode()==200){
                try{receipt=ForgeSyncPayload.receipt(JsonParser.parseString(response.body()).getAsJsonObject(),JsonParser.parseString(payload).getAsJsonObject());}catch(RuntimeException ignored){}
            }
            if(receipt!=ForgeSyncPayload.Receipt.REJECTED){
                sent=uploaded;lastUpload=System.currentTimeMillis();statusUploadAt=lastUpload;retryAt=0;
                statusText=receipt==ForgeSyncPayload.Receipt.ACCEPTED?"Relay confirmed current data saved. Refresh the phone app.":"Upload sent, but the relay cannot confirm it. Update forge-service.js on the server.";revision++;
            }else {retryAt=System.currentTimeMillis()+30000;statusText=error==null && response.statusCode()==409?"Relay rejected an older snapshot. Check PC time and retry Force sync.":"Upload not confirmed; retrying in 30 seconds.";revision++;}
        }));
    }
    private ForgeRelaySync(){}
}
