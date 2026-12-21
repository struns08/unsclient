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
    private static final Pattern READY=Pattern.compile("(Pickobulus|Mining Speed Boost|Maniac Miner) is now available!$");
    private static String ability="";
    private static long started;
    private static boolean pickobulusAnnounced;
    static void chat(String raw) {
        var match=READY.matcher(raw.replaceAll("§.","").strip());
        if(!match.find()) return;
        ready(match.group(1));
    }
    static void pickobulusCoolingDown() {pickobulusAnnounced=false;}
    static void ready(String readyAbility) {
        if(!UnsClient.STATS.flag("abilityReady",false)) return;
        var client=Minecraft.getInstance();
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
        if(readyAbility.equalsIgnoreCase("Pickobulus")) {
            if(pickobulusAnnounced) return;
            pickobulusAnnounced=true;
        }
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
        HudFont.draw(g,client.font,label,x+1,1,(alpha<<24)|0x211810,false);
        HudFont.draw(g,client.font,label,x,0,(alpha<<24)|(color&0xffffff),true);
        pose.popMatrix();
    }
    private AbilityReady() {}
}
