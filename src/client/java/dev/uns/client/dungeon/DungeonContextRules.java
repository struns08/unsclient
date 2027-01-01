package dev.uns.client.dungeon;

import java.util.*;
import java.util.regex.Pattern;
import static dev.uns.client.dungeon.DungeonSessionState.Island.*;

/** Corroborate soft API exits with the real sidebar before discarding a run's map. */
final class DungeonContextRules {
    private static final Pattern FLOOR=Pattern.compile("(?i).*the catacombs\\s*\\((?:[FM][1-7]|E)\\).*");
    static DungeonSessionState.Island classify(DungeonSessionState.Island api,List<String> board) {
        var lines=board.stream().map(s->s.replaceAll("§.","").strip()).toList();
        if(lines.stream().anyMatch(s->FLOOR.matcher(s).matches()||s.matches("(?i)(?:Dungeon )?Cleared: \\d+(?:\\.\\d+)?%.*")))return CATACOMBS;
        for(String line:lines) {
            String area="";
            for(char icon:new char[]{'\ue067','\ue020','⏣','⎔'}) {int at=line.indexOf(icon);if(at>=0){area=line.substring(at+1).strip();break;}}
            if(area.equalsIgnoreCase("Dungeon Hub"))return DUNGEON_HUB;
            if((api==OTHER||api==CATACOMBS) && (area.equalsIgnoreCase("Village")||area.equalsIgnoreCase("Hub")||area.equalsIgnoreCase("Your Island")))return OTHER;
        }
        if(api==CATACOMBS)return CATACOMBS;
        // API-only OTHER/HUB flickers are not a new dungeon/world boundary.
        return UNKNOWN;
    }
    private DungeonContextRules() {}
}
