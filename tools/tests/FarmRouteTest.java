package dev.uns.client;

import static dev.uns.client.FarmRoute.*;
import static dev.uns.client.FarmRoute.Event.*;

/** Run without a Minecraft instance. Time is advanced explicitly. */
final class FarmRouteTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(hasDirection(W | A) && hasDirection(S | D) && hasDirection(A), "diagonal and single keys");
        check(!hasDirection(0) && !hasDirection(A | D) && !hasDirection(W | S), "no movement");

        int[] delays = {500, 1500, 1500, 1200, 1000, 500};
        int[] index = {0};
        FarmRoute route = new FarmRoute(() -> delays[index[0]++]);
        check(!route.active() && !route.holdingKeys(), "idle on load");
        route.start(1, 0);
        check(route.tick(499, 0, 0, false) == NONE && !route.holdingKeys(), "start delay");
        check(route.tick(500, 0, 0, false) == MOVE && route.holdingKeys(), "start lane 1");
        for (int t = 1050; t <= 5000; t += 50) {
            double x = Math.min(t, 3000) * .0001;
            double z = Math.max(t - 3000, 0) * .0001;
            check(route.tick(t, x, z, false) == NONE, "travel on either axis");
        }
        route.tick(5050, .3, .2, false);
        check(route.tick(6549, .3, .2, false) == NONE && route.holdingKeys(), "wait at wall");
        check(route.tick(6550, .3, .21, false) == NONE, "movement cancels pending turn");
        route.tick(8100, .3, .21, false);
        check(route.tick(9600, .3, .21, false) == MOVE && route.lane() == 2, "turn once");
        route.tick(9650, .3, .21, false);
        route.pause();
        check(!route.holdingKeys() && route.tick(15000, 0, 0, false) == NONE && route.lane() == 2,
            "pause cancels pending turn and retains lane");
        route.start(route.lane(), 16000);
        check(route.tick(17000, -2, -4, false) == MOVE && route.lane() == 2, "resume on saved lane");
        check(route.tick(17050, -2, -4, true) == END && !route.holdingKeys() && route.lane() == 1,
            "farm end releases input and saves lane 1");
        check(route.tick(17549, -2, -4, true) == NONE, "warp delay");
        check(route.tick(17550, -2, -4, true) == WARP && !route.active(), "warp once and stay paused");
        check(route.tick(30000, -2, -4, true) == NONE, "cannot repeat warp");

        route = new FarmRoute(() -> 1000);
        route.start(2, 0);
        route.tick(1000, 0, 0, false);
        route.tick(1050, 0, 0, false);
        check(route.tick(2050, 0, 0, false) == MOVE && route.lane() == 1, "turn back to lane 1");
        route.tick(2100, 0, 0, false);
        check(route.tick(3100, 0, 0, true) == END && route.lane() == 1, "end beats turn");
        route.pause();
        check(route.tick(9000, 0, 0, true) == NONE, "interruption cancels pending warp");
        System.out.println("Farm route checks passed.");
    }
}
