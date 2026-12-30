package dev.uns.client;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

final class RareDropLog {
    static final int MODULE=96;
    record Entry(long time,String id,String name,long amount,Double value,String source,String magicFind,String location) {}
    private static final List<Entry> entries=new ArrayList<>();
    private static UUID profile;
    static boolean enabled() {return UnsClient.STATS.flag("rareDropLog",false);}
    private static Path file() {return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("uns-drop-log").resolve(profile+".json");}
    private static boolean load() {
        UUID current=ProfileAPI.INSTANCE.getProfileUuid();if(current==null) return false;
        if(current.equals(profile)) return true;
        profile=current;entries.clear();
        if(Files.isRegularFile(file())) try(var reader=Files.newBufferedReader(file())) {
            Entry[] data=new Gson().fromJson(reader,Entry[].class);
            if(data!=null) for(Entry entry:data) if(entry!=null && entry.name()!=null && entry.amount()>0) entries.add(entry);
            if(entries.size()>1000) entries.subList(0,entries.size()-1000).clear();
        } catch(Exception ex) {org.slf4j.LoggerFactory.getLogger("Uns").warn("Could not read rare-drop history",ex);}
        return true;
    }
    static List<Entry> entries() {return load()?entries.reversed().stream().toList():List.of();}
    static void chat(Component message) {
        if(!enabled() && !SlayerSessionSummary.enabled()) return;
        var mc=Minecraft.getInstance();if(mc.player==null || ActualGameChat.isPlayerMessage(message.getString())) return;
        var drop=DropRecordRules.parse(message.getString(),mc.getUser().getName());if(drop.isEmpty()) return;
        var data=drop.get();var item=DropAlerts.itemStack(message,data.name());
        String id=item.isEmpty()?null:ItemStackExtensionsKt.getApiId(item);
        if(id==null || id.isBlank()) id=tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo.INSTANCE.getIdByName(data.name());
        boolean bazaar=UnsClient.STATS.option("rareDropLogPrice",0,2)==1;
        Double value=RareDropTitle.totalPrice(id,data.count(),bazaar);
        var island=tech.thatgravyboat.skyblockapi.api.location.LocationAPI.INSTANCE.getIsland();
        var entry=new Entry(System.currentTimeMillis(),id==null?"":id,data.name(),data.count(),value,bazaar?"Bazaar instant sell":"NPC sell",data.magicFind(),island==null?"":island.name());
        SlayerSessionSummary.drop(id,data.count());
        if(!enabled() || !load()) return;
        entries.add(entry);if(entries.size()>1000) entries.removeFirst();save();
    }
    static void clear() {if(load()) {entries.clear();save();}}
    private static void save() {
        try {Files.createDirectories(file().getParent());Path temp=file().resolveSibling(profile+".tmp");
            Files.writeString(temp,new Gson().toJson(entries));Files.move(temp,file(),StandardCopyOption.REPLACE_EXISTING);
        } catch(Exception ex) {org.slf4j.LoggerFactory.getLogger("Uns").warn("Could not save rare-drop history",ex);}
    }
    private RareDropLog() {}
}
