package dev.uns.client;

import net.minecraft.client.Minecraft;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;

/** Toggle mouse-look without holding down any gameplay inputs. */
public final class MouseLock {
    private static Object world;
    private static boolean locked;
    public static boolean enabled() {return UnsClient.STATS.flag("mouseLock",false);}
    private static boolean allowed() {
        var mc=Minecraft.getInstance();if(mc.player==null || !SkyblockContext.onSkyblock(mc)) return false;
        var island=LocationAPI.INSTANCE.getIsland();
        return !UnsClient.STATS.flag("mouseLockGardenOnly",true) || island!=null && island.name().equals("GARDEN");
    }
    public static boolean active() {return enabled() && locked && allowed() && Minecraft.getInstance().gui.screen()==null;}
    public static void tick(Minecraft mc) {
        if(world!=mc.level || !enabled() || !allowed()) {locked=false;world=mc.level;}
        while(UnsClient.mouseLockKey.consumeClick()) if(enabled() && allowed() && mc.gui.screen()==null) {
            locked=!locked;
            mc.player.sendSystemMessage(ChatMessages.prefix().append(net.minecraft.network.chat.Component.literal(locked?"Mouse lock activated.":"Mouse lock deactivated.").withColor(locked?0x55ff55:0xff5555)));
        }
    }
    private MouseLock() {}
}
