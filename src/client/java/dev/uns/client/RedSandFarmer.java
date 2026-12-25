package dev.uns.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import static dev.uns.client.FarmerSafety.status;

public final class RedSandFarmer {
    static final RedSandRoute route = new RedSandRoute(FabricLoader.getInstance().getConfigDir().resolve("rsm_route.txt"));
    private static final RedSandTools tools = new RedSandTools();
    private static final double LOOKAHEAD_TIME = 0.24;
    private static final double TURN_RESPONSE = 0.05;
    private static final double BRAKE_ANGLE = 50;
    private static final float MINING_PITCH = 60.0F;
    private static LocalPlayer player;
    private static int index, segment, slowTicks;
    private static long lastFrame;
    private static boolean aligningYaw, aligningPitch, forward, sprint, attack;
    private static double lastX, lastY, lastZ, speed, expectedSpeed;
    private static float expectedYaw, expectedPitch;

    private RedSandFarmer() {}

    static boolean enabled() { return UnsClient.STATS.flag("redSandFarmer", false); }
    static boolean drill() { return UnsClient.STATS.flag("redSandDrill", false); }
    static boolean filet() { return UnsClient.STATS.flag("redSandFilet", false); }

    static int displayedSegment(double x, double z) {
        return player == null ? route.nearestSegment(x, z) : segment;
    }

    static void init() {
        if (enabled()) route.load();
        tools.register();
        RedSandMarkers.register();
        ClientTickEvents.START_CLIENT_TICK.register(RedSandFarmer::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("uns", "red_sand_camera"),
            (graphics, delta) -> {
                if (player != null) frame(delta.getGameTimeDeltaPartialTick(false));
            });
    }

    public static boolean holds(KeyMapping key) {
        if (player == null || PictureInPicture.settling()) return false;
        var options = Minecraft.getInstance().options;
        return key == options.keyUp && forward || key == options.keySprint && sprint
            || key == options.keyAttack && attack
            || key == options.keyUse && tools.usingFilet() && player.isUsingItem();
    }

    static boolean running() { return player != null; }

    private static void showPoint() {
        status("Mining · Point " + (segment + 1) + "/" + route.waypointCount());
    }

    private static void start(LocalPlayer local) {
        if (!route.load()) { status(route.error()); return; }
        if (route.waypointCount() < 4) { status("Add at least 4 waypoints"); return; }
        route.build();
        index = nearest(local.getX(), local.getZ(), 0, route.size() - 1);
        if (distance(index, local.getX(), local.getZ()) > 4.0) {
            status("Move within 4 blocks of the route");
            return;
        }
        if (!tools.start(local, drill(), filet())) { status("Put a shovel in your hotbar"); return; }
        ProgrammableFarmer.pause();
        player = local;
        segment = index / RedSandRoute.PER_SEGMENT;
        lastX = player.getX();
        lastY = player.getY();
        lastZ = player.getZ();
        slowTicks = 0;
        speed = expectedSpeed = 0;
        aligningYaw = aligningPitch = true;
        expectedYaw = player.getYRot();
        expectedPitch = player.getXRot();
        RedSandAim.resetTurnRemainders();
        lastFrame = System.nanoTime();
        showPoint();
    }

    public static void stop() {
        if (player == null) return;
        var local = player;
        player = null;
        forward = sprint = attack = false;
        tools.cancel(local);
    }

    private static void tick(Minecraft client) {
        boolean pressed = false;
        while (UnsClient.redSandKey.consumeClick()) pressed = true;
        if (player == null && !pressed) return;
        try {
            if (!enabled()) { stop(); return; }
            String problem = FarmerSafety.interruption(client);
            if (problem != null) { FarmerSafety.interrupt(problem); return; }
            if (client.gameMode == null || (player != null && player != client.player)) {
                FarmerSafety.interrupt("World changed");
            } else if (pressed) {
                if (player == null) start(client.player);
                else { stop(); status("Mining stopped"); }
            } else {
                move();
            }
        } catch (RuntimeException e) {
            if (running()) FarmerSafety.interrupt("Check the log");
            else status("Mining failed · Check the log");
            org.slf4j.LoggerFactory.getLogger("Uns").error("Red Sand/Mycelium Farmer stopped", e);
        }
    }

    private static void move() {
        if (rotationChanged()) { FarmerSafety.interrupt("View changed"); return; }
        double x = player.getX(), z = player.getZ();
        double step = Math.hypot(x - lastX, z - lastZ);
        if (step > 2.0) { FarmerSafety.interrupt("Position changed"); return; }
        double measured = step * 20;
        boolean collision = player.horizontalCollision && !player.minorHorizontalCollision;
        boolean changingHeight = !player.onGround() || Math.abs(player.getY() - lastY) > 0.01;
        if (movementBlocked(measured, forward && !PictureInPicture.settling(), collision, changingHeight)) {
            FarmerSafety.interrupt("Path blocked");
            return;
        }
        speed += (measured - speed) * (measured > speed ? 0.65 : 0.25);
        lastX = x;
        lastY = player.getY();
        lastZ = z;

        index = nearest(x, z, index - 8, index + 48);
        if (distance(index, x, z) > 4.0) { FarmerSafety.interrupt("Off route"); return; }
        if (index / RedSandRoute.PER_SEGMENT != segment) {
            segment = index / RedSandRoute.PER_SEGMENT;
            route.reshuffle(segment);
            showPoint();
        }
        if (PictureInPicture.settling()) {
            forward = sprint = attack = false;
            return;
        }
        // The HUD callback may be skipped while the HUD is hidden.
        if (System.nanoTime() - lastFrame > 55_000_000L) frame(1f);
        double turnAhead = Math.abs(Mth.wrapDegrees(
                heading(ahead(index, Math.max(speed * 0.5, 3.0))) - heading(index)));
        double yawError = Math.abs(Mth.wrapDegrees(heading(index) - player.getYRot()));
        if (aligningYaw) {
            yawError = Math.abs(Mth.wrapDegrees(targetYaw(index, x, z) - player.getYRot()));
            aligningYaw = yawError > 10;
        }
        forward = !aligningYaw && yawError < 80;
        sprint = forward && turnAhead < BRAKE_ANGLE;
        attack = false;
        switch (tools.tick(player)) {
            case MINE -> attack = !aligningPitch || Math.abs(MINING_PITCH - player.getXRot()) <= 3;
            case PAUSE -> { }
            case MISSING_SHOVEL -> FarmerSafety.interrupt("Missing shovel");
        }
    }

    private static boolean movementBlocked(double measured, boolean moving, boolean collision, boolean changingHeight) {
        if (!moving) {
            expectedSpeed = 0;
            slowTicks = 0;
            return false;
        }
        // A fast descent can halve horizontal speed without blocking the path.
        // Cap thresholds in blocks/s so sprint speed cannot turn normal movement into a stall.
        boolean wall = collision && !changingHeight;
        double threshold = wall ? Math.min(6.0, expectedSpeed * 0.35)
                                : Math.min(2.0, expectedSpeed * 0.15);
        if (measured < Math.max(0.2, threshold)) {
            slowTicks++;
            if (wall && measured < 0.2) return true;
            return slowTicks >= (wall ? 2 : 3);
        }
        expectedSpeed += (measured - expectedSpeed) * (measured > expectedSpeed ? 0.65 : 0.25);
        slowTicks = 0;
        return false;
    }

    private static boolean rotationChanged() {
        return FarmerSafety.viewChanged(player, expectedYaw, expectedPitch);
    }

    private static void frame(float partialTick) {
        if (rotationChanged() || PictureInPicture.settling()) return;
        long now = System.nanoTime();
        double dt = Math.min((now - lastFrame) / 1e9, 0.05);
        lastFrame = now;
        var pos = player.getPosition(partialTick);
        follow(pos.x, pos.z, dt);
        expectedYaw = player.getYRot();
        expectedPitch = player.getXRot();
    }

    private static double targetYaw(int cursor, double x, double z) {
        double radius = Mth.clamp(speed * LOOKAHEAD_TIME, 2.5, 12.0);
        return route.pursuit(cursor, x, z, radius).yaw();
    }

    private static void follow(double x, double z, double dt) {
        if (dt <= 0) return;
        // Lokalni indeks ne menja napredak rute niti randomizaciju iz ticka.
        int cursor = nearest(x, z, index - 8, index + 48);
        float yawBefore = RedSandAim.getYaw();
        double error = Mth.wrapDegrees(targetYaw(cursor, x, z) - yawBefore);
        double response = 1.0 - Math.exp(-dt / TURN_RESPONSE);
        double yawVel = Mth.clamp(error * response / dt, -360, 360);

        // Only the initial alignment can move pitch independently of yaw.
        double pitchError = MINING_PITCH - RedSandAim.getPitch();
        if (aligningPitch && Math.abs(pitchError) > 0.35) {
            double pitchVel = Mth.clamp(pitchError * response / dt, -300, 300);
            RedSandAim.turn(yawVel * dt, pitchVel * dt);
        } else {
            aligningPitch = false;
            RedSandAim.turnAlongRoute(yawVel * dt, MINING_PITCH);
        }
    }

    private static int nearest(double x, double z, int from, int to) {
        int best = from;
        double minSq = Double.POSITIVE_INFINITY;
        for (int i = from; i <= to; i++) {
            double[] point = route.sample(i);
            double dx = point[0] - x, dz = point[1] - z;
            double sq = dx * dx + dz * dz;
            if (sq < minSq) {
                minSq = sq;
                best = i;
            }
        }
        return Math.floorMod(best, route.size());
    }

    private static double distance(int i, double x, double z) {
        double[] s = route.sample(i);
        return Math.hypot(s[0] - x, s[1] - z);
    }

    /** Indeks tacke koja je zadati broj blokova dalje po ruti. */
    private static int ahead(int from, double blocks) {
        int i = from;
        double travelled = 0;
        while (travelled < blocks && i < from + route.size()) {
            double[] a = route.sample(i), b = route.sample(++i);
            travelled += Math.hypot(b[0] - a[0], b[1] - a[1]);
        }
        return i;
    }

    /** Smer rute u tacki i, u Minecraft yaw stepenima. */
    private static double heading(int i) {
        double[] a = route.sample(i), b = route.sample(i + 2);
        return Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[1] - a[1]));
    }
}
