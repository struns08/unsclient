package dev.uns.client;

import java.util.regex.Pattern;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Local notifications for mining ability cooldown messages. */
public final class AbilityReady {
    static final String[] SOUNDS={"Off","Pling","Chime","Bell","Level up","XP orb","Harp","Bit","Beacon","Allay"};
    private static final Pattern READY=Pattern.compile("^(?:Your )?(Pickobulus|Mining Speed Boost|Maniac Miner)(?: ability)? is now available!$",Pattern.CASE_INSENSITIVE);
    private static final Pattern USED=Pattern.compile("^You used your (Pickobulus|Mining Speed Boost|Maniac Miner) Pickaxe Ability!$",Pattern.CASE_INSENSITIVE);
    private static String ability="";
    private static long started;
    private static final java.util.Set<String> announced=new java.util.HashSet<>();
    static void reset() {announced.clear();ability="";started=0;}
    static void coolingDown(String name) {
        if(name.isEmpty()) announced.clear();
        else announced.remove(name.toLowerCase(Locale.ROOT));
        if(name.isEmpty() || ability.equalsIgnoreCase(name)) ability="";
    }
    static void chat(String raw) {
        String plain=raw.replaceAll("§.","").strip();
        var used=USED.matcher(plain);
        if(used.matches()) {coolingDown(used.group(1));return;}
        var match=READY.matcher(plain);
        if(!match.find()) return;
        AbilityCooldownHud.abilityReady(match.group(1));
        ready(match.group(1));
    }
    private static void ready(String readyAbility) {
        if(!UnsClient.STATS.flag("abilityReady",false)) return;
        var client=Minecraft.getInstance();
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
        if(!announced.add(readyAbility.toLowerCase(Locale.ROOT))) return;
        ability=UnsClient.STATS.flag("abilityTitle",!UnsClient.STATS.flag("abilityCard",false))
            ?readyAbility:"";
        started=System.currentTimeMillis();
        if(UnsClient.STATS.flag("abilityCard",false)) {
            int duration=new int[]{2000,3000,5000}[UnsClient.STATS.option("abilityDuration",1,3)];
            NotificationHud.show("ABILITY READY",readyAbility+" is available",new ItemStack(Items.BEACON),duration);
        }
        playSound(UnsClient.STATS.option("abilitySound",2,SOUNDS.length));
        if(UnsClient.STATS.flag("abilityChat",true)) client.player.sendSystemMessage(
            ChatMessages.message(readyAbility+" is ready!"));
    }
    static void playSound(int choice) {
        if(choice==0) return;
        var sound=switch(choice) {
            case 1 -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value();
            case 2 -> net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME;
            case 3 -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value();
            case 4 -> net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP;
            case 5 -> net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP;
            case 6 -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP.value();
            case 7 -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BIT.value();
            case 8 -> net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE;
            default -> net.minecraft.sounds.SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
        };
        float volume=volumePercent()/100f;
        var manager=Minecraft.getInstance().getSoundManager();
        manager.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound,1.0f,Math.min(1f,volume)));
        // Minecraft caps individual sounds at full volume. Layer a second instance for boost.
        for(float remaining=volume-1f;remaining>0;remaining-=1f)
            manager.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound,1.0f,Math.min(1f,remaining)));
    }
    static int volumePercent() { return (UnsClient.STATS.option("abilityVolume",2,12)+1)*25; }
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        HudStyle.use(16);
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("abilityReady",false)
            || !UnsClient.STATS.flag("abilityTitle",!UnsClient.STATS.flag("abilityCard",false))
            || ability.isEmpty() || client.gui.screen()!=null || CompletedCommission.titleVisible()
            || !SkyblockContext.onSkyblock(client)) return;
        long elapsed=System.currentTimeMillis()-started;
        int duration=new int[]{2000,3000,5000}[UnsClient.STATS.option("abilityDuration",1,3)];
        if(elapsed>=duration) {ability="";return;}
        float exit=Math.min(1,(duration-elapsed)/350f);
        float opacity=Math.max(0,Math.min(1,exit));
        Component label=HudFont.text(ability.toUpperCase(Locale.ROOT));
        int color=VisualFeatures.color(UnsClient.STATS.option("abilityColor",7,VisualFeatures.PALETTE.length));
        int alpha=Math.max(1,(int)(255*opacity));
        var pose=g.pose();pose.pushMatrix();
        float size=new float[]{0.75f,1f,1.25f,1.5f,2f,2.25f,2.5f}[UnsClient.STATS.option("abilitySize",1,7)];
        float scale=2.2f*size;
        scale=Math.min(scale,(g.guiWidth()-16f)/Math.max(1,client.font.width(label)));
        pose.translate(g.guiWidth()/2f,g.guiHeight()*.37f);
        pose.scale(scale,scale);
        int x=-client.font.width(label)/2;
        HudFont.draw(g,client.font,label,x,0,(alpha<<24)|(color&0xffffff),true);
        pose.popMatrix();
    }
    private AbilityReady() {}
}
