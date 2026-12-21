package me.bleento.legit.client.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import me.bleento.legit.client.controllers.MiningController;
import me.bleento.legit.client.util.WaypointList;
import me.bleento.legit.client.util.WaypointManager;
import net.fabricmc.loader.api.FabricLoader;

import me.bleento.legit.client.util.Point;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class ConfigManager {

    //CONFIG
    public static final double ROTATION_FACTOR = 0.15f;
    public static final double DISTANCE_FACTOR = 1.5f;
    public static final boolean PET_SWAP = false;
    public static final long DELAY = 200L;
    public static final boolean SHOULD_STRAFE = false;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("legit_config.json");

    private ConfigManager() {}

    public static void load() {
        try {
            if (Files.notExists(CONFIG_PATH)) {
                applyDefaults();
                save();
                return;
            }

            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                ConfigJson json = GSON.fromJson(reader, ConfigJson.class);

                MiningController.rotationFactor = json.rotationFactor;
                MiningController.distanceFactor = json.distanceFactor;
                MiningController.petSwap = json.petSwap;
                MiningController.delay = json.delay;
                MiningController.shouldStrafe = json.shouldStrafe;

                WaypointManager.clear();

                if (json.waypoints != null) {
                    json.waypoints.forEach((name, points) -> {
                        var list = WaypointManager.create(name);
                        points.forEach(point -> list.addPoint(point.x(), point.z()));
                    });
                }
            }


        } catch (Exception e) {
            e.printStackTrace();
            applyDefaults();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());

            ConfigJson json = new ConfigJson();

            json.rotationFactor = MiningController.rotationFactor;
            json.distanceFactor = MiningController.distanceFactor;
            json.petSwap = MiningController.petSwap;
            json.delay = MiningController.delay;
            json.shouldStrafe = MiningController.shouldStrafe;

            WaypointManager.getAll().forEach(list -> {
                json.waypoints.put(list.name(), list.getPoints());
            });

            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(json, writer);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void applyDefaults() {
        MiningController.rotationFactor = ROTATION_FACTOR;
        MiningController.distanceFactor = DISTANCE_FACTOR;
        MiningController.petSwap = PET_SWAP;
        MiningController.delay = DELAY;
        MiningController.shouldStrafe = SHOULD_STRAFE;
        MiningController.waypoints.clear();
        MiningController.waypoints.putAll(WaypointManager.getAll().stream().collect(Collectors.toMap(WaypointList::name, WaypointList::getPoints)));
    }

    private static class ConfigJson {
        double rotationFactor = ROTATION_FACTOR;
        double distanceFactor = DISTANCE_FACTOR;
        boolean petSwap = PET_SWAP;
        long delay = DELAY;
        boolean shouldStrafe = SHOULD_STRAFE;
        Map<String, List<Point>> waypoints = new HashMap<>();
    }
}