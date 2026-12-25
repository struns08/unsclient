package dev.uns.client;

import java.util.List;
import java.util.Map;

final class ProfitLedgerTest {
    private static final String RAW = "SAND:1", E = "ENCHANTED_RED_SAND", CUBE = "ENCHANTED_RED_SAND_CUBE";
    private static final Map<String, ProfitLedger.Packing> RECIPES = Map.of(
        E, new ProfitLedger.Packing(RAW, 160, 1),
        CUBE, new ProfitLedger.Packing(E, 160, 1),
        "MULTIPLE", new ProfitLedger.Packing("ORE", 160, 2)
    );

    private static void near(double value, double expected) {
        if (Math.abs(value - expected) > 1e-8 || !Double.isFinite(value))
            throw new AssertionError("Expected " + expected + ", got " + value);
    }

    public static void main(String[] args) {
        var tracker = new ProfitLedger(List.of(RAW, E, CUBE, "MYCEL"), RECIPES::get);
        tracker.change(RAW, 160, 0);
        tracker.change("MYCEL", 15, 50);
        tracker.change("OTHER", 55, 75);
        tracker.settle(1800);
        near(tracker.count(RAW), 160);
        near(tracker.count("MYCEL"), 15);
        near(tracker.count(E), 0);
        near(tracker.count(CUBE), 0);
        near(tracker.count("OTHER"), 0);

        // The compactor can update its output before removing the raw material.
        tracker.change(E, 1, 1900);
        tracker.change(RAW, -160, 1950);
        tracker.settle(3800);
        near(tracker.count(RAW), 160);
        near(tracker.count(E), 0);

        // Moving a stack to a sack and back must not earn coins.
        tracker.change("MYCEL", -15, 4000);
        tracker.change("MYCEL", 15, 5100);
        tracker.change("MYCEL", 15, 6000);
        tracker.change("MYCEL", -15, 6400);
        tracker.settle(8000);
        near(tracker.count("MYCEL"), 15);

        var onlyEnchanted = new ProfitLedger(List.of(E), RECIPES::get);
        onlyEnchanted.change(RAW, 32, 0);
        onlyEnchanted.settle(1800);
        near(onlyEnchanted.count(E), .2);
        onlyEnchanted.change(RAW, -32, 1900);
        onlyEnchanted.change(E, 1, 1950);
        onlyEnchanted.settle(3500);
        near(onlyEnchanted.count(E), 1);
        onlyEnchanted.change(CUBE, 1, 3600);
        onlyEnchanted.settle(5200);
        near(onlyEnchanted.count(E), 161);
        var multi = new ProfitLedger(List.of("MULTIPLE"),RECIPES::get);
        multi.change("ORE", 40, 0);
        multi.settle(1600);
        near(multi.count("MULTIPLE"), .5);
        near(ProfitLedger.sellPrice(10, 12.5), 12.5);
        near(ProfitLedger.sellPrice(10, 9), 10);
        near(ProfitLedger.sellPrice(10, Double.NaN), 10);
        near(ProfitLedger.hourly(100, 30_000), 12_000);
        near(ProfitLedger.hourly(1, 0), 0);
        System.out.println("Profit ledger checks passed");
    }
}
