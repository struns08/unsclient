package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Exact account-name matching for actual tab-listed player entities only. */
public final class PlayerGlow {
    private static String cached="";
    private static Set<String> selected=Set.of();
    static List<String> names() {
        Map<String,String> result=new LinkedHashMap<>();
        for(String value:UnsClient.STATS.textOption("playerGlowNames","").split(",")) {
            String name=value.strip();
            if(name.matches("[A-Za-z0-9_]{1,16}")) result.putIfAbsent(name.toLowerCase(Locale.ROOT),name);
        }
        return List.copyOf(result.values());
    }
    private static void save(List<String> names) {
        UnsClient.STATS.setTextOption("playerGlowNames",String.join(", ",names));UnsClient.STATS.save();
    }
    static int add(String value) {
        String name=value.strip();
        if(!name.matches("[A-Za-z0-9_]{1,16}")) return reply("Enter a player username: 1–16 letters, numbers or underscores.");
        List<String> names=new ArrayList<>(names());
        if(names.stream().anyMatch(n->n.equalsIgnoreCase(name))) return reply(name+" is already on the Player Glow list.");
        names.add(name);UnsClient.STATS.setFlag("playerGlow",true);save(names);
        return reply("Added "+name+" to Player Glow.");
    }
    static int remove(String value) {
        List<String> names=new ArrayList<>(names());
        if(!names.removeIf(n->n.equalsIgnoreCase(value.strip()))) return reply(value+" is not on the Player Glow list.");
        save(names);return reply("Removed "+value+" from Player Glow.");
    }
    static int list() {return reply("Player Glow: "+(names().isEmpty()?"No players added.":String.join(", ",names())));}
    private static int reply(String text) {
        var player=Minecraft.getInstance().player;if(player!=null) player.sendSystemMessage(ChatMessages.message(text));return 1;
    }
    public static boolean matches(Entity entity) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("playerGlow",false) || !(entity instanceof Player player) || !entity.isAlive()
                || client.level==null || entity.level()!=client.level || client.getConnection()==null) return false;
        var info=client.getConnection().getPlayerInfo(player.getUUID());
        if(info==null || !info.getProfile().name().equalsIgnoreCase(player.getGameProfile().name())) return false;
        String raw=UnsClient.STATS.textOption("playerGlowNames","");
        if(!raw.equals(cached)) {cached=raw;selected=new HashSet<>();for(String name:names()) selected.add(name.toLowerCase(Locale.ROOT));}
        return selected.contains(player.getGameProfile().name().toLowerCase(Locale.ROOT));
    }
    static String colorKey(String name) {return "playerGlowColor."+name.toLowerCase(Locale.ROOT);}
    static int colorIndex(String name) {
        return UnsClient.STATS.option(colorKey(name),UnsClient.STATS.option("playerGlowColor",7,VisualFeatures.PALETTE.length),VisualFeatures.PALETTE.length);
    }
    public static int color(Entity entity) {
        String name=((Player)entity).getGameProfile().name();
        return VisualFeatures.color(colorIndex(name))&0xffffff;
    }
    private PlayerGlow() {}
}
