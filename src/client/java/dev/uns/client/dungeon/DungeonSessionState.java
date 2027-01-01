package dev.uns.client.dungeon;

import java.util.Objects;
import java.util.UUID;

/** A confirmed dungeon belongs to a world/profile, not to a single scoreboard refresh. */
final class DungeonSessionState {
    private static final long EXIT_CONFIRM_MS=2000;
    enum Island { CATACOMBS, DUNGEON_HUB, OTHER, UNKNOWN }
    record State(boolean reset,boolean entered,boolean active,boolean skyblock,boolean hub){}
    private Object world;
    private UUID profile;
    private boolean active;
    private Island exiting=Island.UNKNOWN;
    private long exitSince;

    State update(Object nextWorld,UUID nextProfile,boolean modulesEnabled,boolean hasPlayer,boolean skyblockEvidence,Island island,long now){
        if(!modulesEnabled || nextWorld==null){boolean reset=world!=null || active;clear();return new State(reset,false,false,false,false);}
        boolean boundary=world!=nextWorld || profile!=null && nextProfile!=null && !Objects.equals(profile,nextProfile);
        if(boundary){active=false;exiting=Island.UNKNOWN;exitSince=0;profile=nextProfile;}
        world=nextWorld;if(nextProfile!=null)profile=nextProfile;
        boolean wasActive=active;
        if(hasPlayer && skyblockEvidence && island==Island.CATACOMBS){active=true;exiting=Island.UNKNOWN;exitSince=0;}
        else if(active && hasPlayer && skyblockEvidence && (island==Island.DUNGEON_HUB || island==Island.OTHER)){
            if(exiting!=island){exiting=island;exitSince=now;}
            else if(now-exitSince>=EXIT_CONFIRM_MS){active=false;exiting=Island.UNKNOWN;exitSince=0;}
        }else {exiting=Island.UNKNOWN;exitSince=0;}
        boolean entered=!wasActive && active;
        return new State(boundary || wasActive!=active,entered,active,active || skyblockEvidence,!active && skyblockEvidence && island==Island.DUNGEON_HUB);
    }
    void clear(){world=null;profile=null;active=false;exiting=Island.UNKNOWN;exitSince=0;}
}
