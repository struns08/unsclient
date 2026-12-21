package me.bleento.legit.client.controllers;

import me.bleento.legit.client.ui.FishingHUD;
import me.bleento.legit.client.util.Utils;

public class FishingController {

    private static boolean enabled = false;
    private static boolean catching = false;
    private static int state = 0;
    private static long startTime = 0;
    private static int catches = 0;
    private static final long DELAY = 100; // Time between reel in and cast
    private static final Runnable[] FISH_SEQUENCE = new Runnable[] {
            () -> PlayerController.use(true),
            () -> PlayerController.use(false),
            () -> PlayerController.use(true),
            () -> PlayerController.use(false)
    };
    public static int getCatches() {
        return catches;
    }
    public static boolean isEnabled() {
        return enabled;
    }
    public static void onSound(String soundId) {
        if (!enabled || PlayerController.minecraftClient.player == null) return;

        if (state == 0 && (soundId.contains("experience_orb.pickup")))
        {
            PlayerController.echo("Fish detected! (XP Orb Sound)");
            catching = true;
        }
    }
    public static void tick() {
        if(!enabled) return;

        if(catching)
        {
            if (System.currentTimeMillis() - startTime < Utils.NoisePer(DELAY, 0.1)) return;
            FISH_SEQUENCE[state].run();
            state++;
            startTime = System.currentTimeMillis();
            if(state == 4)
            {
                state = 0;
                catching = false;
                catches++;
            }
        }
    }
    public static void fishingSwitch() {
        if (PlayerController.minecraftClient.player == null) return;
        enabled = !enabled;
        if(!enabled)
        {
            PlayerController.echo("Fishing Macro Disabled");
            enabled = false;
            state = 0;
            return;
        }

        int rodSlot = PlayerController.getSlotWithItemInHotbar("rod");
        if (rodSlot == -1) {
            PlayerController.echo("No fishing rod found in hotbar!");
            enabled = false;
            return;
        }
        PlayerController.hotbarSelectSlot(rodSlot);
        PlayerController.echo("Fishing Macro Enabled");
        enabled = true;
        FishingHUD.setStartTime(System.currentTimeMillis());
        catches = 0;
    }
}
