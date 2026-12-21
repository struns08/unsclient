package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import java.util.*;

/** Reads only the scoreboard already present on the client. */
final class SkyblockContext {
    private SkyblockContext() {}
    /** Match the order used by the game's player list before reading its widgets. */
    static List<String> tabLines(Minecraft client) {
        if(client.getConnection()==null) return List.of();
        return client.getConnection().getOnlinePlayers().stream()
            .sorted(Comparator.<net.minecraft.client.multiplayer.PlayerInfo>comparingInt(p->-p.getTabListOrder())
                .thenComparingInt(p->p.getGameMode()==GameType.SPECTATOR?1:0)
                .thenComparing(p->p.getTeam()==null?"":p.getTeam().getName())
                .thenComparing(p->p.getProfile().name(),String::compareToIgnoreCase))
            .map(p->p.getTabListDisplayName()).filter(Objects::nonNull)
            .map(c->clean(c.getString())).toList();
    }
    static boolean onSkyblock(Minecraft client) {
        if(client.level==null || client.getCurrentServer()==null) return false;
        String host=client.getCurrentServer().ip.toLowerCase(Locale.ROOT).split(":")[0];
        if(!host.equals("hypixel.net") && !host.endsWith(".hypixel.net")) return false;
        var objective=client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        return objective!=null && clean(objective.getDisplayName().getString()).toUpperCase(Locale.ROOT).contains("SKYBLOCK");
    }
    static String area(Minecraft client) {
        if(!onSkyblock(client)) return "";
        var board=client.level.getScoreboard();
        var objective=board.getDisplayObjective(DisplaySlot.SIDEBAR);
        for(var entry:board.listPlayerScores(objective)) {
            var team=board.getPlayersTeam(entry.owner());
            // Hypixel often places the whole line in the team's prefix and suffix.
            String line=team!=null
                ? team.getPlayerPrefix().getString()+team.getPlayerSuffix().getString()
                : entry.display()!=null?entry.display().getString():entry.owner();
            line=clean(line).strip();
            int marker=-1;
            for(char icon:new char[]{'\ue067','\ue020','⏣','⎔'}) {
                marker=line.indexOf(icon);
                if(marker>=0) break;
            }
            if(marker>=0) {
                String name=line.substring(marker+1).strip();
                if(!name.isEmpty() && name.length()<=48) return name;
            }
        }
        return "";
    }
    static List<String> scoreboardLines(Minecraft client) {
        if(!onSkyblock(client)) return List.of();
        var board=client.level.getScoreboard();
        var objective=board.getDisplayObjective(DisplaySlot.SIDEBAR);
        List<String> lines=new ArrayList<>();
        for(var entry:board.listPlayerScores(objective)) {
            var team=board.getPlayersTeam(entry.owner());
            String line=team!=null?team.getPlayerPrefix().getString()+team.getPlayerSuffix().getString():
                entry.display()!=null?entry.display().getString():entry.owner();
            lines.add(clean(line).strip());
        }
        return lines;
    }
    private static String clean(String s) { return s.replaceAll("§.", ""); }
}
