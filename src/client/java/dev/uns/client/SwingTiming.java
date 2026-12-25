package dev.uns.client;

/** Times only the first-person pose. A cutoff shortens the cycle without speeding up the stroke. */
record SwingTiming(long started, long duration, long cycle, boolean queued) {
    static SwingTiming start(long now, int ticks, int speed, int cutoff) {
        long duration = Math.round(ticks * 50_000_000d * 100 / speed);
        return new SwingTiming(now, duration, Math.round(duration * (cutoff / 100d)), false);
    }

    boolean finished(long now) {
        return now - started >= (queued ? 2 * cycle : cycle);
    }

    // A new press replaces both the current stroke and any pending follow-up.
    SwingTiming restart(long now) {
        return new SwingTiming(now, duration, cycle, false);
    }

    // Keep at most one follow-up. Mining can request a swing every tick.
    SwingTiming repeat(long now) {
        if (cycle == duration) return this;
        if (queued && now - started < cycle) return this;
        return new SwingTiming(queued ? started + cycle : started, duration, cycle, true);
    }

    float progress(long now) {
        long elapsed = now - started;
        if (elapsed <= 0 || finished(now)) return 0f;
        if (elapsed >= cycle) elapsed -= cycle;
        return (float) (elapsed / (double) duration);
    }
}
