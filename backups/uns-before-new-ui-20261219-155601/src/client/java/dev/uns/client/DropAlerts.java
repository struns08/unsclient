package dev.uns.client;

import java.util.ArrayDeque;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

/** Displays local SkyBlock drop messages using the item name supplied by the server. */
public final class DropAlerts {
    private record Alert(Component message,long start) {}
    private static final ArrayDeque<Alert> alerts=new ArrayDeque<>();
    private static final Pattern DROP=Pattern.compile("^(RARE|VERY RARE|CRAZY RARE|INSANE) (DROP|REWARD)!\\s*(.+)$");
    private static final Pattern PET=Pattern.compile("^(PET DROP|RARE CROP)!\\s*(.+)$");
    private DropAlerts() {}
    public static void chat(Component message,boolean overlay) {
        var client=Minecraft.getInstance();
        if(overlay || !UnsClient.STATS.flag("dropAlerts",false) || !SkyblockContext.onSkyblock(client)) return;
        String raw=message.getString().replaceAll("§.","").strip();
        var m=DROP.matcher(raw);
        if(m.matches()) {
            if(m.group(2).equals("REWARD") && (client.player==null ||
                !m.group(3).contains(client.getUser().getName()+" found "))) return;
        } else {
            var other=PET.matcher(raw);
            if(!other.matches()) return;
        }
        add(message.copy());
    }
    private static void add(Component message) {
        if(alerts.size()>=3) alerts.removeFirst();
        alerts.addLast(new Alert(message,System.currentTimeMillis()));
        if(UnsClient.STATS.flag("dropSound",true)) Minecraft.getInstance().getSoundManager().play(
            net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,1f,0.75f));
    }
    public static void preview() {
        add(Component.literal("RARE DROP! ").withStyle(ChatFormatting.GOLD,ChatFormatting.BOLD)
            .append(Component.literal("Poisonous Potato ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal("(+74✯ Magic Find)").withStyle(ChatFormatting.AQUA)));
    }
    public static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        if(!UnsClient.STATS.flag("dropAlerts",false) || Minecraft.getInstance().gui.screen()!=null) return;
        long now=System.currentTimeMillis();
        int duration=(UnsClient.STATS.option("dropDuration",1,4)+1)*1000;
        alerts.removeIf(a->now-a.start>=duration);
        var font=Minecraft.getInstance().font;
        float scale=2.2f*new float[]{1f,1.5f,2f,2.5f}[UnsClient.STATS.option("dropSize",0,4)];
        int row=0;
        for(var a:alerts.reversed()) {
            float age=now-a.start;
            float enter=Math.min(1,age/220f),exit=Math.min(1,(duration-age)/350f);
            int alpha=Math.max(1,(int)(255*Math.min(enter,exit)));
            Component line=a.message;
            float fit=Math.min(scale,Math.max(.5f,(g.guiWidth()-20f)/Math.max(1,font.width(line))));
            var pose=g.pose();pose.pushMatrix();
            pose.translate(g.guiWidth()/2f,g.guiHeight()*.37f+row*(font.lineHeight*fit+8)-8*(1-enter));
            pose.scale(fit,fit);
            // Render the server's original component throughout the animation.
            g.text(font,line,-font.width(line)/2,0,(alpha<<24)|0xffffff,true);
            pose.popMatrix();row++;
        }
    }
}
