package dev.uns.client;

import java.nio.file.Files;
import java.util.List;

/** Run without a Minecraft installation. Only edits a temporary copy. */
final class RedSandRouteTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("uns-route-test");
        var file = dir.resolve("rsm_route.txt");
        try {
            var route = new RedSandRoute(file);
            check(route.load() && route.waypointCount() == 0 && !Files.exists(file), "new route");
            check(!route.add(Double.NaN, 0, 100) && !Files.exists(file), "skip invalid positions");
            check(route.add(-12.25, 4.5, 150), "create file");
            check(Files.readString(file).strip().equals("-12.25 4.50 150.00"), "write X Z Y");

            var original = List.of("# route", "0 0", "", "10 0 150", "10 10 149", "0 10 149");
            Files.write(file, original);
            check(route.load() && route.waypointCount() == 4, "load mixed RSM formats");
            check(Double.isNaN(route.point(0).y()) && route.point(2).y() == 149, "optional height");
            check(route.nearestSegment(4, 0) == 0 && route.nearestSegment(0, 6) == 3, "closing segment");
            route.build();
            check(route.size() == 4 * RedSandRoute.PER_SEGMENT, "sample all four segments");
            check(route.sample(route.size()) == route.sample(0), "wrap forward");
            check(route.sample(-1) == route.sample(route.size() - 1), "wrap backward");
            for (int i = 0; i < route.size(); i++) {
                if (i % RedSandRoute.PER_SEGMENT == 0) route.reshuffle(i / RedSandRoute.PER_SEGMENT);
                var point = route.sample(i);
                var direction = route.pursuit(i, point[0], point[1], 2.5);
                check(Double.isFinite(direction.yaw()), "finite heading");
                if (i == 0) check(direction.x() > 0, "follow file order");
            }
            check(route.add(8, -2.5, 158.25) && route.waypointCount() == 5, "append");
            check(route.remove(4) && Files.readAllLines(file).equals(original), "preserve untouched lines");
            check(route.remove(1) && route.point(1).z() == 10 && route.point(2).x() == 0, "remove middle");
            check(!route.remove(-1) && !route.remove(3), "invalid indices");
            Files.write(file, original);
            check(!route.remove(0) && Files.readAllLines(file).equals(original), "protect external changes");
            check(route.load() && route.error() == null, "reload");
            Files.writeString(file, "1 2 3\nNaN 5\n");
            check(!route.load() && route.error().contains("line 2"), "identify invalid line");
            check(!route.add(1, 2, 3) && Files.readString(file).equals("1 2 3\nNaN 5\n"), "preserve bad file");
            System.out.println("Red Sand/Mycelium route checks passed");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
