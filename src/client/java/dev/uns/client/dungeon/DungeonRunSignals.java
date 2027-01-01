package dev.uns.client.dungeon;

/** API flags can outlive a world transfer; consume fresh edges, not stale true snapshots. */
final class DungeonRunSignals {
    record Signals(boolean enterBoss,boolean complete) {}
    private boolean bossArmed,completionArmed;
    Signals update(boolean boss,boolean completed,boolean localBoss) {
        if(!boss)bossArmed=true;
        if(!completed)completionArmed=true;
        boolean enter=boss&&bossArmed&&!localBoss;
        return new Signals(enter,completed&&completionArmed&&(localBoss||enter));
    }
    void reset() {bossArmed=completionArmed=false;}
    static boolean finishMessage(String raw) {
        String s=raw.replaceAll("§.","").strip();
        if(s.endsWith("became a ghost.")||s.contains(" defeated by "))return false;
        return s.equals("☠ You were defeated!")||s.equals("☠ You were defeated.")||s.equals("EXTRA STATS")
            ||s.startsWith("☠ Defeated ")&&!s.contains(": ");
    }
}
