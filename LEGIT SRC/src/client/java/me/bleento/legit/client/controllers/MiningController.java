package me.bleento.legit.client.controllers;

import me.bleento.legit.client.assets.Sequences;
import me.bleento.legit.client.util.ContainerTitleDetector;
import me.bleento.legit.client.util.Utils;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import me.bleento.legit.client.assets.enums.MiningScriptState;
import me.bleento.legit.client.util.Point;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MiningController {

    public static final Map<String, List<Point>> waypoints = new HashMap<>();

    public static MiningScriptState currentScriptState = MiningScriptState.NONE;
    public static MiningScriptState previousScriptState = MiningScriptState.NONE;
    public static List<Point> path = new ArrayList<>();
    public static List<Point> currentPath = new ArrayList<>();
    public static int currentIndex = 0;

    public static double rotationFactor;
    public static double distanceFactor;
    public static boolean petSwap;
    public static long delay;
    public static boolean shouldStrafe;

    private static boolean registeredAbilityListener = false;
    private static boolean registeredFuelListener = false;
    private static int abilityState = 0;
    private static int refuelState = 0;
    private static long startTime;
    public static int shovelSlot = -1;
    public static int drillSlot = -1;
    public static int rodSlot = -1;
    private static boolean hasAbiphone = false;
    private static Runnable[] sequence;
    public static final String[] fuels = {"sunflower oil", "oil barrel", "biofuel", "goblin egg"};

    public static double computeYawToBlock(double targetX, double targetZ) {
        double playerX = PlayerController.minecraftClient.player.getX();
        double playerZ = PlayerController.minecraftClient.player.getZ();

        double dX = targetX + 0.5f - playerX;
        double dZ = targetZ + 0.5f - playerZ;

        double yaw = Math.toDegrees(Math.atan2(-dX, dZ));
        yaw = ((yaw + 180) % 360 + 360) % 360 - 180;
        return yaw;
    }
    public static double distanceToBlock(double blockX, double blockZ) {
        double playerX = PlayerController.minecraftClient.player.getX();
        double playerZ = PlayerController.minecraftClient.player.getZ();

        return Math.sqrt(Math.pow(playerX - blockX, 2) + Math.pow(playerZ - blockZ, 2));
    }
    public static void tick() {
        if (currentScriptState == MiningScriptState.NONE) return;
        if (PlayerController.minecraftClient.player == null) return;
        switch (currentScriptState) {
            case RED_SAND:
                tickRedSand();
                break;
            case END_STONE:
                tickEndStone();
                break;
            case USING_ABILITY:
                tickAbility();
                break;
            case REFUELING:
                tickRefuel();
                break;
        }
    }
    public static void tickRedSand() {
        PlayerController.moveForward(true);
        PlayerController.sprint(true);
        PlayerController.attack(true);
        PlayerController.hotbarSelectSlot(shovelSlot);
    }
    public static void tickEndStone() {
        PlayerController.moveForward(true);
        PlayerController.sprint(true);
        PlayerController.attack(true);
        PlayerController.hotbarSelectSlot(drillSlot);
    }
    public static void tickAbility(){
        PlayerController.moveForward(true);
        PlayerController.sprint(true);
        PlayerController.attack(false);
        if (System.currentTimeMillis() - startTime < Utils.NoisePer(delay, 0.1)) return;
        switch (previousScriptState) {
            case RED_SAND:
                sequence = petSwap ? Sequences.PETSWAP_SEQUENCE_RED_SAND : Sequences.NORMAL_SEQUENCE_RED_SAND;
                sequence[abilityState].run();
                abilityState++;
                startTime = System.currentTimeMillis();

                if (abilityState >= sequence.length) {
                    currentScriptState = previousScriptState;
                    abilityState = 0;
                }
            case END_STONE:
                sequence = petSwap ? Sequences.PETSWAP_SEQUENCE_END_STONE : Sequences.NORMAL_SEQUENCE_END_STONE;
                sequence[abilityState].run();
                abilityState++;
                startTime = System.currentTimeMillis();

                if (abilityState >= sequence.length) {
                    currentScriptState = previousScriptState;
                    abilityState = 0;
                }
        }
    }
    public static void tickRefuel(){
        PlayerController.stopAllInput();
        if (System.currentTimeMillis() - startTime < Utils.NoisePer(delay, 0.1)) return;
        sequence = Sequences.REFUEL_SEQUENCE;
        if(refuelState == 1)
        {
            if(ContainerTitleDetector.checkGuiOpened("drill anvil")){
                PlayerController.echo("1 if");
                sequence[refuelState].run();
                refuelState++;
            }
            else return;
        }
        else
        {
            PlayerController.echo("2 if");
            sequence[refuelState].run();
            refuelState++;
        }

        startTime = System.currentTimeMillis();
        if(refuelState >= sequence.length){
            currentScriptState = previousScriptState;
            refuelState = 0;
        }
    }
    public static void handleSlots() {
            shovelSlot = PlayerController.getSlotWithItemInHotbar("shovel");
            drillSlot = PlayerController.getSlotWithItemInHotbar("drill");
            if (drillSlot == -1) drillSlot = PlayerController.getSlotWithItemInHotbar("pickaxe");
            rodSlot = PlayerController.getSlotWithItemInHotbar("rod");
            if (rodSlot == -1) rodSlot = PlayerController.getSlotWithItemInHotbar("hook");
            hasAbiphone = PlayerController.hasItem("abiphone");
    }
    public static void updateRotation() {
        if (currentPath.isEmpty()) return;

        Point point = currentPath.get(currentIndex);

        double targetYaw = computeYawToBlock(point.x(), point.z());

        double rotationOffset = 0;
        boolean moveLeft = false;
        boolean moveRight = false;

        if (shouldStrafe) {
            double currentYaw = PlayerController.minecraftClient.player.getYaw();
            double yawForStrafeLeft = targetYaw + 45;
            double yawForStrafeRight = targetYaw - 45;

            double diffLeft = Math.abs(((yawForStrafeLeft - currentYaw + 180) % 360 + 360) % 360 - 180);
            double diffRight = Math.abs(((yawForStrafeRight - currentYaw + 180) % 360 + 360) % 360 - 180);

            if (diffLeft < diffRight) {
                moveLeft = true;
                rotationOffset = 45;
            } else {
                moveRight = true;
                rotationOffset = -45;
            }
        }
        PlayerController.moveLeft(moveLeft);
        PlayerController.moveRight(moveRight);

        double finalTargetYaw = targetYaw + rotationOffset;

        double currentYaw = PlayerController.minecraftClient.player.getYaw();
        double yawDiff = ((finalTargetYaw - currentYaw + 180) % 360 + 360) % 360 - 180;
        double newYaw = currentYaw + yawDiff * rotationFactor;

        CameraController.setRotation(newYaw, 80.0);

        if (distanceToBlock(point.x(), point.z()) < distanceFactor) {
            if(currentIndex == 0) noisePath();
            currentIndex = (currentIndex + 1) % currentPath.size();

            PlayerController.moveLeft(false);
            PlayerController.moveRight(false);
        }
    }
    public static void registerAbilityListener() {
        ClientReceiveMessageEvents.CHAT.register((message, signed, overlay, parameters, instant) -> {
            if (message.getString().toLowerCase().contains("is now available!")) {
                previousScriptState = currentScriptState;
                currentScriptState = MiningScriptState.USING_ABILITY;
                startTime = System.currentTimeMillis();
            }
        });
    }
    public static void registerFuelListener(){
        ClientReceiveMessageEvents.CHAT.register((message, signed, overlay, parameters, instant) -> {
            if (message.getString().toLowerCase().contains("is close to empty!")) {
                previousScriptState = currentScriptState;
                currentScriptState = MiningScriptState.REFUELING;
                startTime = System.currentTimeMillis();
            }
        });
    }
    public static void noisePath(){
        currentPath.clear();
        double noiseFactor = 1;
        for (Point point : path)
        {
            currentPath.add(new Point(Utils.NoiseNum(point.x(), noiseFactor), Utils.NoiseNum(point.z(), noiseFactor)));
        }
    }
    public static void setCurrentPath(String name) {
        if (!waypoints.containsKey(name)) {
            PlayerController.echo("Waypoint list not found: " + name);
            return;
        }

        List<Point> points = waypoints.get(name);
        if (points == null || points.isEmpty()) {
            PlayerController.echo("Waypoint list is empty: " + name);
            return;
        }

        path = new ArrayList<>(points);
        currentPath = new ArrayList<>(path);
        currentIndex = 0;
    }
    public static void toggle(MiningScriptState state) {
        if (currentScriptState == state) {
            currentScriptState = MiningScriptState.NONE;
            PlayerController.stopAllInput();
        } else {
            previousScriptState = state;
            currentScriptState = MiningScriptState.USING_ABILITY;
            initMining();
        }
    }
    private static void initMining() {
        if (path.isEmpty()) {
            PlayerController.echo("Use /waypoints select <name> first.");
            currentScriptState = MiningScriptState.NONE;
            return;
        }

        handleSlots();

        if(!hasAbiphone && currentScriptState != MiningScriptState.RED_SAND)
        {
            PlayerController.echo("Missing abiphone!");
            currentScriptState = MiningScriptState.NONE;
            return;
        }
        if(drillSlot == -1)
        {
            PlayerController.echo("Missing mining tool in hotbar!");
            currentScriptState = MiningScriptState.NONE;
            return;
        }
        if(currentScriptState == MiningScriptState.RED_SAND && shovelSlot == -1)
        {
            PlayerController.echo("Missing shovel in hotbar!");
            currentScriptState = MiningScriptState.NONE;
            return;
        }
        if(petSwap && rodSlot == -1)
        {
            PlayerController.echo("Missing rod in hotbar!");
            currentScriptState = MiningScriptState.NONE;
            return;
        }

        noisePath();
        currentIndex = 0;

        if (!registeredAbilityListener) {
            registerAbilityListener();
            registeredAbilityListener = true;
        }
        if (!registeredFuelListener && previousScriptState == MiningScriptState.END_STONE)
        {
            registerFuelListener();
            registeredFuelListener = true;
        }
    }
}
