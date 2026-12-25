package dev.uns.client;

import java.util.*;
import java.util.function.Function;

/** Net changes within a material family. All times are monotonic milliseconds. */
final class ProfitLedger {
    private static final long SETTLE_MS = 1500;
    record Packing(String input, long count, int output) {}
    private record Unit(String base, double scale) {}
    private record Change(long time, String target, double units) {}

    private final Function<String, Packing> recipes;
    private final Map<String, Unit> units = new HashMap<>();
    private final Map<String, List<String>> targets = new HashMap<>();
    private final Map<String, Deque<Change>> pending = new HashMap<>();
    private final Map<String, Double> harvested = new HashMap<>();

    ProfitLedger(Collection<String> selected, Function<String, Packing> recipes) {
        this.recipes = recipes;
        for (String id : selected) targets.computeIfAbsent(unit(id).base, k -> new ArrayList<>()).add(id);
    }

    private Unit unit(String id) {
        return units.computeIfAbsent(id, source -> {
            double scale = 1;
            var seen = new HashSet<String>();
            while (seen.add(source) && seen.size() <= 8) {
                Packing p = recipes.apply(source);
                if (p == null || p.output <= 0 || p.count <= p.output || seen.contains(p.input)) break;
                scale *= p.count / (double) p.output;
                source = p.input;
            }
            return new Unit(source, scale);
        });
    }

    // A selected raw item and its enchanted form must never both earn the same drop.
    private String target(String source, Unit from, List<String> choices) {
        if (choices.contains(source)) return source;
        String closest = choices.getFirst();
        double best = Double.POSITIVE_INFINITY;
        for (String id : choices) {
            double ratio = unit(id).scale / from.scale;
            double distance = Math.max(ratio, 1 / ratio);
            if (distance < best) {
                best = distance;
                closest = id;
            }
        }
        return closest;
    }

    void change(String source, long delta, long now) {
        if (delta == 0) return;
        Unit from = unit(source);
        var choices = targets.get(from.base);
        if (choices == null) return;
        var queue = pending.computeIfAbsent(from.base, k -> new ArrayDeque<>());
        settle(queue, now);
        double remaining = delta * from.scale;
        // Inventory and sack updates, or the two sides of compacting, may arrive in either order.
        while (!queue.isEmpty() && Math.signum(remaining) != Math.signum(queue.getFirst().units)) {
            Change first = queue.removeFirst();
            remaining += first.units;
            if (Math.abs(remaining) < 1e-9) return;
            if (Math.signum(remaining) == Math.signum(first.units)) {
                queue.addFirst(new Change(first.time, first.target, remaining));
                return;
            }
        }
        queue.addLast(new Change(now, target(source, from, choices), remaining));
    }

    private void settle(Deque<Change> queue, long now) {
        while (!queue.isEmpty() && now - queue.getFirst().time >= SETTLE_MS) {
            var entry = queue.removeFirst();
            if (entry.units > 0) harvested.merge(entry.target, entry.units, Double::sum);
        }
    }

    void settle(long now) {
        pending.values().removeIf(queue -> {
            settle(queue, now);
            return queue.isEmpty();
        });
    }

    double count(String id) {
        return harvested.getOrDefault(id, 0d) / unit(id).scale;
    }

    static double sellPrice(double npc, double bazaar) {
        return Math.max(Double.isFinite(npc) ? Math.max(npc, 0) : 0,
            Double.isFinite(bazaar) ? Math.max(bazaar, 0) : 0);
    }

    static double hourly(double total, long elapsed) {
        return elapsed <= 0 ? 0 : total * 3_600_000d / elapsed;
    }
}
