package dev.uns.client;

/** Standalone checks using a six-tick (300 ms) swing and a simulated clock. */
final class SwingTimingTest {
    private static final long MS = 1_000_000L;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var full = SwingTiming.start(0, 6, 100, 100);
        check(full.progress(150 * MS) == .5f, "normal speed");
        check(full.repeat(100 * MS).finished(300 * MS), "100% keeps the existing full swing");

        var half = SwingTiming.start(0, 6, 100, 50);
        check(half.progress(75 * MS) == .25f, "cutoff must not accelerate a swing");
        check(!half.finished(150 * MS - 1) && half.finished(150 * MS), "exact cutoff");
        check(half.progress(225 * MS) == 0, "one click cannot loop");

        var repeated = half.repeat(50 * MS).repeat(100 * MS);
        check(repeated.progress(120 * MS) == .4f, "early input does not interrupt the swing");
        check(repeated.progress(150 * MS) == 0 && repeated.progress(225 * MS) == .25f,
            "a buffered hit restarts at the cutoff");
        check(repeated.finished(300 * MS), "rapid hits buffer only one follow-up");
        var fresh = repeated.restart(90 * MS);
        check(fresh.progress(90 * MS) == 0f && !fresh.queued(), "new press clears the buffered hit");
        check(fresh.progress(165 * MS) == .25f && fresh.finished(240 * MS), "restart preserves speed and cutoff");
        var nextClick = fresh.restart(110 * MS);
        check(nextClick.progress(110 * MS) == 0f && !nextClick.finished(240 * MS), "every press restarts the timer");
        check(full.restart(10 * MS).progress(160 * MS) == .5f, "restart also works at full cutoff");

        var continued = repeated.repeat(235 * MS);
        check(continued.progress(375 * MS) == .25f, "consecutive swings stay on time");
        check(continued.finished(450 * MS), "stop when input ends");

        for (int speed : new int[]{5, 100, 200, 300}) {
            for (int cutoff = 1; cutoff <= 100; cutoff++) {
                var animation = SwingTiming.start(0, 6, speed, cutoff);
                long end = 300 * MS * cutoff / speed;
                check(animation.progress(end / 2) == cutoff / 200f, "speed and cutoff are independent");
                check(!animation.finished(end - 1) && animation.finished(end), "cutoff at each speed");
            }
        }
        System.out.println("Swing timing checks passed.");
    }
}
