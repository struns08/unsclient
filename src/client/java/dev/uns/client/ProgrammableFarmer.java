package dev.uns.client;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

public final class ProgrammableFarmer {
    private static final FarmRoute ROUTE = new FarmRoute(() -> ThreadLocalRandom.current().nextInt(500, 1501));
    private static LocalPlayer player;
    private static ClientLevel level;
    private static BlockPos end;
    private static int held;
    private static double lastX, lastZ;
    private static float yaw, pitch;

    private ProgrammableFarmer() {}

    static boolean enabled() { return UnsClient.STATS.flag("programmableFarmer", false); }

    static void setEnabled(boolean enabled) {
        UnsClient.STATS.setFlag("programmableFarmer", enabled);
        if (!enabled) pause();
    }

    static int keys(int lane) {
        return UnsClient.STATS.option("farmerKeys" + lane, lane == 1 ? FarmRoute.A : FarmRoute.D, 16);
    }

    static void toggleKey(int lane, int key) {
        UnsClient.STATS.setOption("farmerKeys" + lane, keys(lane) ^ key);
    }

    static int savedLane() { return UnsClient.STATS.option("farmerLane", 0, 2) + 1; }
    static void setLane(int lane) { UnsClient.STATS.setOption("farmerLane", lane - 1); }

    private static void saveLane() {
        if (savedLane() == ROUTE.lane()) return;
        setLane(ROUTE.lane());
        UnsClient.STATS.save();
    }

    static BlockPos farmEnd() {
        String saved = UnsClient.STATS.textOption("farmerEnd", "");
        if (saved.isBlank()) return null;
        try {
            return BlockPos.of(Long.parseLong(saved));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static void markEnd(Minecraft client) {
        if (client.player == null || client.level == null) return;
        UnsClient.STATS.setTextOption("farmerEnd", Long.toString(client.player.getOnPos().asLong()));
        UnsClient.STATS.setTextOption("farmerDimension", client.level.dimension().identifier().toString());
    }

    static void reset() {
        pause();
        setLane(1);
        UnsClient.STATS.setOption("farmerKeys1", FarmRoute.A);
        UnsClient.STATS.setOption("farmerKeys2", FarmRoute.D);
        UnsClient.STATS.setTextOption("farmerEnd", "");
        UnsClient.STATS.setTextOption("farmerDimension", "");
    }

    // Add virtual holds to vanilla input. Physical keys and mouse buttons stay untouched.
    public static boolean holds(KeyMapping key) {
        if (!ROUTE.holdingKeys()) return false;
        var options = Minecraft.getInstance().options;
        return key == options.keyAttack
            || key == options.keyUp && (held & FarmRoute.W) != 0
            || key == options.keyLeft && (held & FarmRoute.A) != 0
            || key == options.keyDown && (held & FarmRoute.S) != 0
            || key == options.keyRight && (held & FarmRoute.D) != 0;
    }

    public static void pause() {
        ROUTE.pause();
        player = null;
        level = null;
        end = null;
    }

    static boolean running() { return ROUTE.active(); }

    static void tick(Minecraft client) {
        boolean pressed = false;
        while (UnsClient.farmerKey.consumeClick()) pressed = true;
        if (!pressed && !ROUTE.active()) return;
        if (!enabled()) { pause(); return; }
        String problem = FarmerSafety.interruption(client);
        if (problem != null) { FarmerSafety.interrupt(problem); return; }
        if (ROUTE.active() && (player != client.player || level != client.level)) {
            FarmerSafety.interrupt("World changed");
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (pressed) {
            if (ROUTE.active()) {
                pause();
                FarmerSafety.status("Paused · Lane " + savedLane());
                return;
            }
            for (int lane = 1; lane <= 2; lane++) {
                if (!FarmRoute.hasDirection(keys(lane))) {
                    FarmerSafety.status("Set lane " + lane + " keys");
                    return;
                }
            }
            RedSandFarmer.stop();
            player = client.player;
            level = client.level;
            yaw = player.getYRot();
            pitch = player.getXRot();
            lastX = player.getX();
            lastZ = player.getZ();
            end = level.dimension().identifier().toString().equals(UnsClient.STATS.textOption("farmerDimension", ""))
                ? farmEnd() : null;
            ROUTE.start(savedLane(), now);
            FarmerSafety.status("Starting…");
        }
        boolean atEnd = end != null && end.equals(player.getOnPos());
        if (FarmerSafety.viewChanged(player, yaw, pitch)) {
            FarmerSafety.interrupt("View changed");
            return;
        }
        double x = player.getX(), z = player.getZ();
        if (!atEnd && Math.hypot(x - lastX, z - lastZ) > 2.0) {
            FarmerSafety.interrupt("Position changed");
            return;
        }
        // Stopping at a wall is a normal turn in the Garden.
        lastX = x;
        lastZ = z;
        switch (ROUTE.tick(now, x, z, atEnd)) {
            case NONE -> {}
            case MOVE -> {
                held = keys(ROUTE.lane());
                saveLane();
                FarmerSafety.status("Lane " + ROUTE.lane());
            }
            case END -> {
                saveLane();
                FarmerSafety.status("Warping to Garden…");
            }
            case WARP -> {
                pause();
                client.getConnection().sendCommand("warp garden");
            }
        }
    }
}
