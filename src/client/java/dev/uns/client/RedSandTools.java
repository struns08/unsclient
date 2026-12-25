package dev.uns.client;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Menja alat na klijentskom ticku. Za vreme cooldowna lopata ostaje aktivna. */
final class RedSandTools {
    enum Action { MINE, PAUSE, MISSING_SHOVEL }
    private enum Phase { OFF, MINING, EQUIPPING, EATING, RETURNING }
    private enum Tool { SHOVEL, DRILL, FILET }
    private static final long FILET_DURATION_MS = 60 * 60 * 1000L;
    private static final long MS = 1_000_000L;
    private static final Pattern DRILL = Pattern.compile("(?:MITHRIL|GEMSTONE|TITANIUM)_DRILL_[0-9]+|DIVAN_DRILL");
    private static final Pattern DRILL_NAME = Pattern.compile("\\bdrill\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHOVEL = Pattern.compile("(?:WOOD|STONE|IRON|GOLD|DIAMOND|COPPER|PROMISING)_SPADE|[A-Z_]+_SHOVEL");
    private static final Pattern DURATION = Pattern.compile(
            "(?:(\\d+)m\\s*)?(?:(\\d+(?:\\.\\d+)?)s)?[.!]?");
    private static final Pattern COOLDOWN = Pattern.compile(
            "(?:your pickaxe ability|this ability) is on cooldown for (.+)");
    private static final Pattern USED = Pattern.compile("you used your (.+) pickaxe ability!");
    private static final Pattern READY = Pattern.compile("(?:your )?(.+?)(?: ability)? is now available!");
    private static final Set<String> ABILITIES = Set.of("mining speed boost", "pickobulus", "gemstone infusion",
            "hazardous miner", "maniac miner", "vein seeker", "sheer force", "anomalous desire", "pickaxe ability");

    private Phase phase = Phase.OFF;
    private int shovel, selected, previousCount;
    private Tool temporary;
    private long checkDrill, checkFilet, filetUntil;
    private String filetKey;
    private boolean drillEnabled, filetEnabled;
    private long switchAt, usedAt, ignoreReadyUntil;
    // Prvi klik je dozvoljen odmah. Pauza ne menja rok ni dok cekamo odgovor servera.
    private long nextAttempt = Long.MIN_VALUE;
    private String ability;

    void register() {
        ClientReceiveMessageEvents.GAME.register(this::onMessage);
        ClientReceiveMessageEvents.GAME_CANCELED.register(this::onMessage);
    }

    private static String itemId(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return "";
        var tag = data.copyTag();
        return tag.getStringOr("id", tag.getCompoundOrEmpty("ExtraAttributes").getStringOr("id", ""));
    }

    private static boolean isDrill(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String id = itemId(stack);
        return id.isEmpty() ? stack.is(ItemTags.PICKAXES) && DRILL_NAME.matcher(stack.getHoverName().getString()).find() : DRILL.matcher(id).matches();
    }

    private static boolean isShovel(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String id = itemId(stack);
        // Aspect of the Void i Midas Staff takodje koriste model lopate.
        if (!id.isEmpty()) return SHOVEL.matcher(id).matches();
        return stack.is(ItemTags.SHOVELS) && (!stack.has(DataComponents.CUSTOM_NAME)
                || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains("shovel"));
    }

    private static boolean matches(ItemStack stack, Tool tool) {
        return switch (tool) {
            case SHOVEL -> isShovel(stack);
            case DRILL -> isDrill(stack);
            case FILET -> !stack.isEmpty() && itemId(stack).equals("FILET_O_FORTUNE");
        };
    }

    private static int find(Inventory inv, Tool tool) {
        for (int i = 0; i < Inventory.getSelectionSize(); i++) {
            int slot = (inv.getSelectedSlot() + i) % Inventory.getSelectionSize();
            if (matches(inv.getItem(slot), tool)) return slot;
        }
        return -1;
    }

    boolean start(LocalPlayer player, boolean drill, boolean filet) {
        Inventory inv = player.getInventory();
        shovel = find(inv, Tool.SHOVEL);
        if (shovel < 0) return false;
        drillEnabled = drill;
        filetEnabled = filet;
        checkDrill = checkFilet = Long.MIN_VALUE;
        filetKey = "redSandFiletUntil." + player.getUUID();
        try {
            filetUntil = Long.parseLong(UnsClient.STATS.textOption(filetKey, "0"));
        } catch (NumberFormatException ignored) {
            filetUntil = 0;
        }
        inv.setSelectedSlot(shovel);
        phase = Phase.MINING;
        return true;
    }

    private boolean equip(Inventory inv, Tool tool, long now) {
        int slot = find(inv, tool);
        if (slot < 0) return false;
        var mode = Minecraft.getInstance().gameMode;
        if (mode != null && mode.isDestroying()) mode.stopDestroyBlock();
        temporary = tool;
        selected = slot;
        inv.setSelectedSlot(slot);
        phase = Phase.EQUIPPING;
        switchAt = now + ThreadLocalRandom.current().nextLong(100, 151) * MS;
        return true;
    }

    Action tick(LocalPlayer player) {
        Inventory inv = player.getInventory();
        long now = System.nanoTime();
        if (shovel < 0 || !isShovel(inv.getItem(shovel))) {
            shovel = find(inv, Tool.SHOVEL);
            if (shovel < 0) return Action.MISSING_SHOVEL;
        }
        switch (phase) {
            case MINING -> {
                if (inv.getSelectedSlot() != shovel) inv.setSelectedSlot(shovel);
                if (player.isUsingItem()) return Action.PAUSE;
                if (filetEnabled && now >= checkFilet && System.currentTimeMillis() >= filetUntil) {
                    checkFilet = now + 5000 * MS;
                    if (equip(inv, Tool.FILET, now)) return Action.PAUSE;
                }
                if (drillEnabled && now >= checkDrill && now >= nextAttempt) {
                    checkDrill = now + 5000 * MS;
                    if (equip(inv, Tool.DRILL, now)) return Action.PAUSE;
                }
                return Action.MINE;
            }
            case EQUIPPING -> {
                if (now < switchAt) return Action.PAUSE;
                var mode = Minecraft.getInstance().gameMode;
                if (mode == null || inv.getSelectedSlot() != selected || !matches(inv.getSelectedItem(), temporary)
                        || player.isUsingItem() || (temporary == Tool.DRILL && now < nextAttempt)) {
                    restore(inv);
                    return Action.PAUSE;
                }
                if (temporary == Tool.DRILL) {
                    phase = Phase.RETURNING;
                    long duration = loreCooldown(inv.getSelectedItem());
                    nextAttempt = Long.MAX_VALUE;
                    if (duration > 0) schedule(now + duration);
                    usedAt = now;
                    ignoreReadyUntil = now + 5000 * MS;
                    switchAt = now + ThreadLocalRandom.current().nextLong(100, 151) * MS;
                } else {
                    previousCount = inv.getSelectedItem().getCount();
                    phase = Phase.EATING;
                    switchAt = now + 3000 * MS;
                    checkFilet = now + 60_000 * MS;
                }
                mode.useItem(player, InteractionHand.MAIN_HAND);
            }
            case EATING -> {
                if (consumed(inv)) {
                    rememberFilet();
                    restore(inv);
                } else if (now >= switchAt || inv.getSelectedSlot() != selected) {
                    restore(inv);
                }
            }
            case RETURNING -> {
                if (now >= switchAt) restore(inv);
            }
            case OFF -> { return Action.PAUSE; }
        }
        return Action.PAUSE;
    }

    private boolean consumed(Inventory inv) {
        ItemStack stack = inv.getItem(selected);
        return stack.isEmpty() || (matches(stack, Tool.FILET) && stack.getCount() < previousCount);
    }

    private void rememberFilet() {
        filetUntil = System.currentTimeMillis() + FILET_DURATION_MS;
        UnsClient.STATS.setTextOption(filetKey, Long.toString(filetUntil));
        UnsClient.STATS.save();
    }

    boolean usingFilet() { return phase == Phase.EATING; }

    private void restore(Inventory inv) {
        if (shovel < 0 || !isShovel(inv.getItem(shovel))) shovel = find(inv, Tool.SHOVEL);
        if (shovel >= 0) inv.setSelectedSlot(shovel);
        phase = Phase.MINING;
    }

    void cancel(LocalPlayer player) {
        if (player != null && phase != Phase.OFF && phase != Phase.MINING) {
            Inventory inv = player.getInventory();
            if (usingFilet() && consumed(inv)) rememberFilet();
            if (inv.getSelectedSlot() == selected) restore(inv);
        }
        phase = Phase.OFF;
    }

    private void onMessage(Component message, boolean overlay) {
        if (nextAttempt == Long.MIN_VALUE || ActualGameChat.isPlayerMessage(message.getString())) return;
        String text = message.getString().replaceAll("§.", "").trim().toLowerCase(Locale.ROOT);
        long now = System.nanoTime();
        var ready = READY.matcher(text);
        if (ready.matches() && (ability == null ? ABILITIES.contains(ready.group(1)) : ready.group(1).equals(ability))) {
            // A timed cooldown already owns the next click, even while equipping.
            // A late READY for the previous cycle must not replace the new deadline.
            if (nextAttempt == Long.MAX_VALUE && now >= ignoreReadyUntil) schedule(now);
            return;
        }
        boolean recentClick = usedAt != 0 && now - usedAt <= 5_000 * MS;
        var used = USED.matcher(text);
        if (used.matches()) {
            // Rucna aktivacija tokom pauze ponistava prethodni rok.
            if (!recentClick) {
                nextAttempt = Long.MAX_VALUE;
                ignoreReadyUntil = now + 5_000 * MS;
            }
            usedAt = 0;
            ability = used.group(1);
            return;
        }
        if (!recentClick && !text.startsWith("your pickaxe ability")) return;
        var cooldown = COOLDOWN.matcher(text);
        if (cooldown.matches()) {
            long duration = parseDuration(cooldown.group(1));
            if (duration >= 0) schedule(now + duration);
        }
    }

    private static long loreCooldown(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return -1;
        for (Component line : lore.lines()) {
            String text = line.getString().replaceAll("§.", "").trim().toLowerCase(Locale.ROOT);
            if (text.startsWith("cooldown:")) return parseDuration(text.substring(9).trim());
        }
        return -1;
    }

    private static long parseDuration(String text) {
        var time = DURATION.matcher(text);
        if (!time.matches() || (time.group(1) == null && time.group(2) == null)) return -1;
        double minutes = time.group(1) == null ? 0 : Double.parseDouble(time.group(1));
        double seconds = time.group(2) == null ? 0 : Double.parseDouble(time.group(2));
        return (long) ((minutes * 60 + seconds) * 1_000 * MS);
    }

    private void schedule(long readyAt) {
        usedAt = 0;
        nextAttempt = readyAt + ThreadLocalRandom.current().nextLong(1_000, 2_001) * MS;
    }
}
