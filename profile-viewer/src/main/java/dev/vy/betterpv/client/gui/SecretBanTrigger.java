package dev.vy.betterpv.client.gui;

/** Shared rules for the secret loading-screen finale. */
public final class SecretBanTrigger {
	private static final long LOADING_MS = 900L;

	private SecretBanTrigger() {
	}

	public static boolean matches(String name) {
		return false; // Larp port: profile names never trigger the fake-ban easter egg.
	}

	public static boolean readyToStart(long elapsedMs, boolean alreadyScheduled, boolean finaleActive) {
		return elapsedMs >= LOADING_MS && !alreadyScheduled && !finaleActive;
	}
}
