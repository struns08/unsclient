package com.ihanuat.client.controllers;

import com.ihanuat.client.keybinds.Keybinds;
import com.ihanuat.client.mixin.InvokerMixin;

import java.util.concurrent.ThreadLocalRandom;

public final class AutoAttackController {

    private static final double TARGET_CPS = 10.0;
    private static final double BASE_INTERVAL_MS = 1000.0 / TARGET_CPS;
    private static final double JITTER_FRACTION = 0.10;

    private static long nextAttackAtNanos = 0;
    private static boolean wasHeldLastTick = false;

    private static void scheduleNext() {
        double jitterRange = BASE_INTERVAL_MS * JITTER_FRACTION;
        double jitter = (ThreadLocalRandom.current().nextDouble() * 2.0 - 1.0) * jitterRange;
        double intervalMs = BASE_INTERVAL_MS + jitter;
        nextAttackAtNanos = System.nanoTime() + (long) (intervalMs * 1_000_000L);
    }

    public static void tick() {
        boolean isHeld = Keybinds.AUTO_ATTACKER.isDown();

        if (!isHeld) {
            wasHeldLastTick = false;
            return;
        }

        if (!wasHeldLastTick) {
            attack();
            scheduleNext();
            wasHeldLastTick = true;
            return;
        }

        if (System.nanoTime() >= nextAttackAtNanos) {
            attack();
            scheduleNext();
        }
    }

    private static void attack() {
        ((InvokerMixin) (Object) PlayerController.minecraftClient).ihanuat$invokeStartAttack();
    }
}