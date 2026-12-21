package dev.uns.client;

/** Records only messages accepted by Fabric's server game-message pipeline. */
final class ActualGameChat {
    private static final java.util.regex.Pattern PLAYER_PREFIX = java.util.regex.Pattern.compile(
        "(?i)^\\s*(?:from\\s+)?(?:\\[[^\\]]+\\]\\s*)?[a-z0-9_]{1,16}\\s*(?::|»|>)\\s+.*$");
    private static String latest = "";
    private static long receivedAt;

    static void record(String message) {
        latest = message == null ? "" : message.replaceAll("§.", "").strip();
        if (isPlayerMessage(latest)) latest = "";
        receivedAt = System.nanoTime();
    }

    static boolean isCurrentGameMessage(String message) {
        String clean = message == null ? "" : message.replaceAll("§.", "").strip();
        return !isPlayerMessage(clean) && !latest.isEmpty() && latest.equals(clean)
            && System.nanoTime() - receivedAt < 1_000_000_000L;
    }

    static boolean isPlayerMessage(String message) {
        if (message == null) return false;
        String clean = message.replaceAll("§.", "").strip();
        if (clean.startsWith("[NPC] ")) return false;
        return PLAYER_PREFIX.matcher(clean).matches();
    }

    static boolean consumeSackMessage() {
        String message = latest;
        latest = "";
        return System.nanoTime() - receivedAt < 1_000_000_000L && message.startsWith("[Sacks]");
    }

    private ActualGameChat() {}
}
