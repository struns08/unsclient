package dev.uns.client;

import java.util.function.IntSupplier;

/** Two alternating lanes. All times are monotonic milliseconds. */
final class FarmRoute {
    static final int W = 1, A = 2, S = 4, D = 8;
    private static final double EPSILON = 0.0001;
    private enum Phase { PAUSED, STARTING, MOVING, AT_WALL, AT_END }
    enum Event { NONE, MOVE, END, WARP }

    private final IntSupplier delay;
    private Phase phase = Phase.PAUSED;
    private int lane = 1;
    private long due;
    private double lastX, lastZ;

    FarmRoute(IntSupplier delay) {
        this.delay = delay;
    }

    static boolean hasDirection(int keys) {
        int forward = keys & (W | S);
        int sideways = keys & (A | D);
        return forward == W || forward == S || sideways == A || sideways == D;
    }

    int lane() { return lane; }
    boolean active() { return phase != Phase.PAUSED; }
    boolean holdingKeys() { return phase == Phase.MOVING || phase == Phase.AT_WALL; }

    void start(int savedLane, long now) {
        lane = savedLane;
        phase = Phase.STARTING;
        due = now + delay.getAsInt();
    }

    void pause() {
        phase = Phase.PAUSED;
    }

    Event tick(long now, double x, double z, boolean atEnd) {
        if (phase == Phase.PAUSED) return Event.NONE;
        if (phase == Phase.AT_END) {
            if (now < due) return Event.NONE;
            pause();
            return Event.WARP;
        }
        if (atEnd) {
            phase = Phase.AT_END;
            lane = 1;
            due = now + delay.getAsInt();
            return Event.END;
        }
        if (phase == Phase.STARTING) {
            if (now < due) return Event.NONE;
        } else if (Math.abs(x - lastX) > EPSILON || Math.abs(z - lastZ) > EPSILON) {
            // Sliding along a wall is still movement. Cancel any pending turn.
            lastX = x;
            lastZ = z;
            phase = Phase.MOVING;
            return Event.NONE;
        } else if (phase == Phase.MOVING) {
            phase = Phase.AT_WALL;
            due = now + delay.getAsInt();
            return Event.NONE;
        } else {
            if (now < due) return Event.NONE;
            lane = lane == 1 ? 2 : 1;
        }
        lastX = x;
        lastZ = z;
        phase = Phase.MOVING;
        return Event.MOVE;
    }
}
