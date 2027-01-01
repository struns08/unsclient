package dev.uns.client.dungeon;

/** Reject lagged action-bar counters from the previous room before they hide new waypoints. */
final class SecretCountRules {
    static boolean accept(int found,int total,int roomTotal,long sinceRoomChange,boolean stillInRoom){
        return stillInRoom && sinceRoomChange>=250 && roomTotal>0 && total==roomTotal && found>=0 && found<=total;
    }
    private SecretCountRules(){}
}
