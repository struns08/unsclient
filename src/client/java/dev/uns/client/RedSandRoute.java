package dev.uns.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Zatvorena ruta: waypointi, bocna randomizacija i centripetalni Catmull-Rom. */
final class RedSandRoute {
    public static final int PER_SEGMENT = 32;
    private static final double MAX_OFFSET = 0.5;

    record Waypoint(double x, double z, double y, int line) {}
    private final Path file;
    private final List<Waypoint> points = new ArrayList<>();
    private List<String> lines = List.of();
    private final Random random = new Random();
    private double[] offsets = new double[0];
    private double[][] samples = new double[0][];
    private String error;

    RedSandRoute(Path file) { this.file = file; }

    String error() { return error; }
    Waypoint point(int index) { return points.get(index); }

    // RSM stores X Z and optionally Y. Preserve comments and untouched lines verbatim.
    boolean load() {
        points.clear();
        samples = new double[0][];
        error = null;
        try {
            lines = Files.notExists(file) ? List.of() : Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\\s+");
                try {
                    if (p.length != 2 && p.length != 3) throw new NumberFormatException();
                    points.add(new Waypoint(coordinate(p[0]), coordinate(p[1]),
                        p.length == 3 ? coordinate(p[2]) : Double.NaN, i));
                } catch (NumberFormatException e) {
                    points.clear();
                    error = "Invalid waypoint on line " + (i + 1) + " of rsm_route.txt";
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            error = "Cannot read rsm_route.txt";
            return false;
        }
    }

    private static double coordinate(String raw) {
        double number = Double.parseDouble(raw);
        if (!valid(number)) throw new NumberFormatException();
        return number;
    }

    private static boolean valid(double value) {
        return Double.isFinite(value) && Math.abs(value) <= 30_000_000;
    }

    boolean add(double x, double z, double y) {
        if (!valid(x) || !valid(z) || !valid(y)) return false;
        var edited = new ArrayList<>(lines);
        edited.add(String.format(Locale.ROOT, "%.2f %.2f %.2f", x, z, y));
        return save(edited);
    }

    boolean remove(int index) {
        if (index < 0 || index >= points.size()) return false;
        var edited = new ArrayList<>(lines);
        edited.remove(point(index).line());
        return save(edited);
    }

    private boolean save(List<String> edited) {
        if (error != null) return false;
        try {
            if (Files.notExists(file) ? !lines.isEmpty() : !lines.equals(Files.readAllLines(file))) {
                error = "Route changed on disk. Reload it before editing.";
                return false;
            }
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(), "rsm_route", ".tmp");
            try {
                Files.write(tmp, edited);
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
            return load();
        } catch (IOException e) {
            error = "Cannot save rsm_route.txt";
            return false;
        }
    }

    /** Projekcija na fiksne deonice za prikaz dok igrac rucno prati rutu. */
    int nearestSegment(double x, double z) {
        int best = 0;
        double minSq = Double.POSITIVE_INFINITY;
        for (int i = 0; i < points.size(); i++) {
            Waypoint a = point(i), b = point((i + 1) % points.size());
            double dx = b.x - a.x, dz = b.z - a.z;
            double lengthSq = dx * dx + dz * dz;
            if (lengthSq == 0) continue;
            double t = Math.clamp(((x - a.x) * dx + (z - a.z) * dz) / lengthSq, 0, 1);
            double ex = x - (a.x + t * dx), ez = z - (a.z + t * dz);
            double sq = ex * ex + ez * ez;
            if (sq < minSq || (sq == minSq && t == 0)) {
                best = i;
                minSq = sq;
            }
        }
        return best;
    }

    public int waypointCount() { return points.size(); }
    public int size() { return samples.length; }
    public double[] sample(int i) { return samples[Math.floorMod(i, samples.length)]; }

    record Direction(double x, double z) {
        double yaw() {
            return Math.toDegrees(Math.atan2(-x, z));
        }
    }

    /** Pure Pursuit: prvi izlaz putanje iz kruga oko igraca, u smeru kretanja. */
    Direction pursuit(int index, double x, double z, double radius) {
        double[] a = sample(index);
        double ax = a[0] - x, az = a[1] - z;
        // Pri povratku na rutu i najblizi uzorak mora biti unutar kruga.
        double radiusSq = Math.max(radius * radius, ax * ax + az * az + 1.0);
        double[] farthest = a;
        double maxSq = ax * ax + az * az;
        for (int i = 1; i <= size(); i++) {
            double[] b = sample(index + i);
            double bx = b[0] - x, bz = b[1] - z;
            double distSq = bx * bx + bz * bz;
            if (distSq >= radiusSq) {
                double dx = bx - ax, dz = bz - az;
                double lenSq = dx * dx + dz * dz;
                double dot = ax * dx + az * dz;
                double inside = radiusSq - ax * ax - az * az;
                double t = (Math.sqrt(dot * dot + lenSq * inside) - dot) / lenSq;
                return new Direction(ax + t * dx, az + t * dz);
            }
            if (distSq > maxSq) {
                farthest = b;
                maxSq = distSq;
            }
            ax = bx;
            az = bz;
        }
        // Kratka petlja moze cela biti unutar kruga.
        return new Direction(farthest[0] - x, farthest[1] - z);
    }

    public void build() {
        offsets = new double[points.size()];
        for (int i = 0; i < offsets.length; i++) newOffset(i);
        samples = new double[points.size() * PER_SEGMENT][];
        for (int i = 0; i < points.size(); i++) buildSegment(i);
    }

    /** Menja tacku daleko ispred igraca i preracunava 4 segmenta koja je koriste. */
    public void reshuffle(int currentSegment) {
        int n = points.size();
        int i = (currentSegment + n / 2) % n;
        newOffset(i);
        for (int s = i - 2; s <= i + 1; s++) buildSegment(Math.floorMod(s, n));
    }

    private void newOffset(int i) {
        double v = 0.6 * offsets[i] + random.nextGaussian() * 0.2;
        offsets[i] = Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, v));
    }

    private double[] waypoint(int i) {
        int n = points.size();
        Waypoint prev = points.get(Math.floorMod(i - 1, n));
        Waypoint p = points.get(Math.floorMod(i, n));
        Waypoint next = points.get(Math.floorMod(i + 1, n));
        double dx = next.x - prev.x, dz = next.z - prev.z;
        double len = Math.max(Math.hypot(dx, dz), 1e-6);
        double o = offsets[Math.floorMod(i, n)];
        return new double[]{p.x - dz / len * o, p.z + dx / len * o};
    }

    private void buildSegment(int s) {
        double[] p0 = waypoint(s - 1), p1 = waypoint(s), p2 = waypoint(s + 1), p3 = waypoint(s + 2);
        double t1 = knot(0, p0, p1), t2 = knot(t1, p1, p2), t3 = knot(t2, p2, p3);
        for (int k = 0; k < PER_SEGMENT; k++) {
            double t = t1 + (t2 - t1) * k / PER_SEGMENT;
            double[] a1 = lerp(p0, p1, 0, t1, t), a2 = lerp(p1, p2, t1, t2, t), a3 = lerp(p2, p3, t2, t3, t);
            double[] b1 = lerp(a1, a2, 0, t2, t), b2 = lerp(a2, a3, t1, t3, t);
            samples[s * PER_SEGMENT + k] = lerp(b1, b2, t1, t2, t);
        }
    }

    private static double knot(double t, double[] a, double[] b) {
        return t + Math.max(Math.sqrt(Math.hypot(b[0] - a[0], b[1] - a[1])), 1e-4);
    }

    private static double[] lerp(double[] a, double[] b, double ta, double tb, double t) {
        double w = (t - ta) / (tb - ta);
        return new double[]{a[0] + (b[0] - a[0]) * w, a[1] + (b[1] - a[1]) * w};
    }
}
