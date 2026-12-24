package dev.uns.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Configures the installed Skyblocker Dungeon engine without copying its runtime or saving its config. */
final class DungeonTools {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(DungeonTools.class);
    private static final String CONFIG_MANAGER = "de.hysky.skyblocker.config.SkyblockerConfigManager";
    private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("skyblocker");
    record Option(String title, boolean initial, String... fields) {
        String key() { return "dungeons." + fields[0]; }
        boolean enabled() { return UnsClient.STATS.flag(key(), initial); }
    }
    static final List<Option> PUZZLES = List.of(
        new Option("Three Weirdos", true, "puzzleSolvers.solveThreeWeirdos"),
        new Option("Higher or Lower Blaze", true, "puzzleSolvers.blazeSolver"),
        new Option("Creeper Beams", true, "puzzleSolvers.creeperSolver"),
        new Option("Ouro Trivia", true, "puzzleSolvers.solveTrivia"),
        new Option("Tic-Tac-Toe", true, "puzzleSolvers.solveTicTacToe"),
        new Option("Waterboard", true, "puzzleSolvers.waterboardOneFlow"),
        new Option("Silverfish Ice Path", true, "puzzleSolvers.solveSilverfish"),
        new Option("Ice Fill", true, "puzzleSolvers.solveIceFill"),
        new Option("Boulder", true, "puzzleSolvers.solveBoulder"),
        new Option("Teleport Maze", true, "puzzleSolvers.solveTeleportMaze")
    );
    static final Option TERMINALS = new Option("Terminal solvers", true, "terminals.solveOrder",
        "terminals.solveColor", "terminals.solveSameColor", "terminals.solveStartsWith");
    static final List<Option> FEATURES = List.of(
        new Option("Secret waypoints", true, "secretWaypoints.enableSecretWaypoints"),
        new Option("Dungeon map", true, "dungeonMap.enableMap"),
        new Option("Dungeon score HUD", true, "dungeonScore.enableScoreHUD"),
        new Option("Player secrets tracker", false, "playerSecretsTracker"),
        new Option("Door and key highlights", true, "doorHighlight.enableDoorHighlight", "highlightDoorKeys"),
        new Option("Starred mob glow", true, "starredMobGlow"),
        new Option("Dungeon class glow", false, "classBasedPlayerGlow"),
        new Option("Rare room alerts", true, "rareRoomAlert.enabled"),
        new Option("Spirit Leap overlay", true, "leapOverlay.enableLeapOverlay"),
        new Option("Professor and Guardian helpers", true, "theProfessor.fireFreezeStaffTimer", "theProfessor.floor3GuardianHealthDisplay"),
        new Option("Livid highlight", true, "livid.enableLividColorBoundingBox"),
        new Option("Blood Camp helper", false, "bloodCampHelper"),
        new Option("Floor 7 device solvers", true, "devices.solveSimonSays", "devices.solveLightsOn",
            "devices.solveArrowAlign", "devices.solveTargetPractice"),
        new Option("Floor 7 terminal waypoints", true, "goldor.enableGoldorWaypoints"),
        new Option("Floor 7 terminal HUD", true, "terminalHud.enableTerminalHud"),
        new Option("Reward chest helpers", true, "croesusHelper", "dungeonChestProfit.enableProfitCalculator", "dungeonChestProfit.croesusProfit"),
        new Option("Party Finder", false, "fancyPartyFinder"),
        new Option("Salvage and sell highlights", true, "salvageHelper", "sellableItemsHighlighter")
    );

    private record Binding(Option option, Object owner, Field field, boolean previous) {}
    private static final List<Binding> bindings = new ArrayList<>();
    private static Object boundConfig;
    private static Method getter;
    private static boolean failed;
    private static int ticks;

    static boolean enabled() { return UnsClient.STATS.flag("dungeons", false); }
    static boolean hasProvider() { return INSTALLED && !failed; }
    static boolean providerReady() { return hasProvider() && boundConfig != null; }

    static void tick() {
        if (++ticks % 20 == 0 && enabled()) apply();
    }

    static void apply() {
        if (!enabled()) {
            restore();
            return;
        }
        if (!hasProvider()) return;
        try {
            if (getter == null) getter = Class.forName(CONFIG_MANAGER).getMethod("get");
            Object config = getter.invoke(null);
            Object dungeons = config.getClass().getField("dungeons").get(config);
            if (boundConfig != dungeons) {
                restore();
                for (Option option : PUZZLES) bind(dungeons, option);
                bind(dungeons, TERMINALS);
                for (Option option : FEATURES) bind(dungeons, option);
                boundConfig = dungeons;
            }
            for (Binding binding : bindings) {
                binding.field().setBoolean(binding.owner(), binding.option().enabled());
            }
        } catch (ReflectiveOperationException | LinkageError failure) {
            restore();
            failed = true;
            LOGGER.warn("Could not connect Dungeons to the installed Skyblocker version", failure);
        }
    }

    private static void bind(Object root, Option option) throws ReflectiveOperationException {
        for (String path : option.fields()) {
            Object owner = root;
            String[] parts = path.split("\\.");
            for (int i = 0; i < parts.length - 1; i++) {
                owner = owner.getClass().getField(parts[i]).get(owner);
            }
            Field field = owner.getClass().getField(parts[parts.length - 1]);
            bindings.add(new Binding(option, owner, field, field.getBoolean(owner)));
        }
    }

    private static void restore() {
        for (Binding binding : bindings) {
            try {
                binding.field().setBoolean(binding.owner(), binding.previous());
            } catch (IllegalAccessException failure) {
                LOGGER.warn("Could not restore Skyblocker setting {}", binding.field().getName(), failure);
            }
        }
        bindings.clear();
        boundConfig = null;
    }

    static void openProviderSettings(Screen parent) {
        if (!hasProvider()) return;
        try {
            Object screen = Class.forName(CONFIG_MANAGER).getMethod("createGUI", Screen.class, String.class)
                .invoke(null, parent, "dungeons");
            if (screen instanceof Screen settings) Minecraft.getInstance().gui.setScreen(settings);
        } catch (ReflectiveOperationException | LinkageError failure) {
            LOGGER.warn("Could not open Skyblocker Dungeon settings", failure);
        }
    }

    private DungeonTools() {}
}
