package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;

/** One request per connection, after the Hypixel main lobby has finished syncing. */
final class AutoJoinSkyblock {
    private static long connectedAt;
    static boolean enabled() {return UnsClient.STATS.flag("autoJoinSkyblock",false);}
    static void connected() {connectedAt=System.nanoTime()/1_000_000L;}
    static void reset() {connectedAt=0;}
    static void tick(Minecraft mc) {
        if(connectedAt==0)return;
        if(!enabled()){reset();return;}
        long elapsed=System.nanoTime()/1_000_000L-connectedAt;
        if(elapsed>20_000){reset();return;}
        if(mc.player==null || mc.level==null || mc.getConnection()==null || mc.getCurrentServer()==null)return;
        if(!UnsClient.isHypixelAddress(mc.getCurrentServer().ip) || SkyblockContext.onSkyblock(mc)){reset();return;}
        var objective=mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        String title=objective==null?"":objective.getDisplayName().getString();
        if(elapsed>=2000 && mainLobby(title)) {
            reset(); // Clear before sending; lobby transfers must not create a command loop.
            mc.getConnection().sendCommand("skyblock");
        }
    }
    static boolean mainLobby(String title) {
        String clean=title.replaceAll("§.","").strip().toUpperCase(java.util.Locale.ROOT);
        return clean.equals("HYPIXEL") || clean.equals("HYPIXEL NETWORK") || clean.equals("MAIN LOBBY");
    }
    private AutoJoinSkyblock() {}
}
