package com.ihanuat.client.controllers;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.EnumMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;

public class GardenController {
    public enum RelativeDirection {
        FORWARD, RIGHT, BACKWARD, LEFT
    }
    public enum FarmingState {
        NONE, WCP, SCMR, WART, COCOA, MELON_PUMPKIN // WCP - Wheat, Carrot, Potato ; SCMR - Sunflower, Cane, Moonflower, Rose
    }

    public static final int MAX_PATH_LENGTH = 5000;
    public static int maxPrio = 0;
    public record SimplifiedBlock(BlockPos pos, int prio, boolean isTurn) {}
    public static FarmingState farmingState = FarmingState.NONE;
    public static BlockPos startBlockPos;
    public static BlockPos endBlockPos;
    public static List<SimplifiedBlock> path = new ArrayList<>();
    public static final Map<RelativeDirection, Direction> orientationMap = new EnumMap<>(RelativeDirection.class);

    public static int currentPathIndex = 0;
    public static boolean movementDirection = true; // true = left, false = right
    public static long turnCooldownUntil = 0;
    private static final long TURN_COOLDOWN_MS = 5000;
    
    public static void pathCreator() {
        Level level = PlayerController.minecraftClient.level; // level - svet u kome je igrac
        BlockPos playerPos = findPlayerPos();
        float yaw = PlayerController.minecraftClient.player.getYRot();
        getOrientationMap(yaw);

        path.clear();
        int prio = 1;
        boolean movementDirection = true; //true left, false right
        BlockPos currentBlockPos = playerPos;
        path.add(new SimplifiedBlock(currentBlockPos, 0, false));

        while (prio < MAX_PATH_LENGTH)
        {
            if(isAboveGlowstone(level, currentBlockPos))
            {
                path.add(new SimplifiedBlock(currentBlockPos, prio, false));
                maxPrio = prio;
                break;
            }
            BlockPos forwardBlockPos = currentBlockPos.relative(orientationMap.get(RelativeDirection.FORWARD));
            if(isWalkable(level, forwardBlockPos))
            {
                path.add(new SimplifiedBlock(currentBlockPos, prio, false));
                prio++;
                currentBlockPos = forwardBlockPos;
            }
            else
            {
                if(movementDirection)
                {
                    BlockPos sideBlockPos = currentBlockPos.relative(orientationMap.get(RelativeDirection.LEFT));
                    if(isWalkable(level, sideBlockPos))
                    {
                        path.add(new SimplifiedBlock(currentBlockPos, prio, false));
                        prio++;
                        currentBlockPos = sideBlockPos;
                    }
                    else
                    {
                        path.add(new SimplifiedBlock(currentBlockPos, prio, true));
                        prio++;
                        movementDirection = !movementDirection;
                    }
                }
                else
                {
                    BlockPos sideBlockPos = currentBlockPos.relative(orientationMap.get(RelativeDirection.RIGHT));
                    if(isWalkable(level, sideBlockPos))
                    {
                        path.add(new SimplifiedBlock(currentBlockPos, prio, false));
                        prio++;
                        currentBlockPos = sideBlockPos;
                    }
                    else
                    {
                        path.add(new SimplifiedBlock(currentBlockPos, prio, true));
                        prio++;
                        movementDirection = !movementDirection;
                    }
                }
            }
        }

    }

    private static void getOrientationMap(float yaw) {
        Direction forward = Direction.fromYRot(yaw);

        orientationMap.put(RelativeDirection.FORWARD, forward);
        orientationMap.put(RelativeDirection.RIGHT, forward.getClockWise());
        orientationMap.put(RelativeDirection.BACKWARD, forward.getOpposite());
        orientationMap.put(RelativeDirection.LEFT, forward.getCounterClockWise());
    }
    private static BlockPos findPlayerPos() {
        return BlockPos.containing(PlayerController.minecraftClient.player.getX(),
                            PlayerController.minecraftClient.player.getY() + 0.6, //0.6 za parcija;ne blokove, soulsand/slab...
                            PlayerController.minecraftClient.player.getZ());
    }
    private static boolean isWalkable(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.WATER);
    }
    private static boolean isAboveSeaLantern(Level level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.SEA_LANTERN);
    }
    private static boolean isAboveGlowstone(Level level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.GLOWSTONE);
    }
    private static void highlightPath() {
        HighlightController.clear();
        for (SimplifiedBlock simplifiedBlock : path) {
            float t = (float) simplifiedBlock.prio / maxPrio;
            float r = t;
            float g = 1f;
            float b = 1f - t;

            HighlightController.highlight(simplifiedBlock.pos, r, g, b, 0.1f);
        }
    }
    public static void test(){
        pathCreator();
        highlightPath();
    }


    // FARMING PART

    public static void farmWCPN() {
        pathCreator();
        highlightPath();
        currentPathIndex = 0;
        movementDirection = true;
        turnCooldownUntil = 0;
        farmingState = FarmingState.WCP;
    }
    public static void tick() {
        switch (farmingState) {
            case WCP:
                PlayerController.moveForward(true);

                if (currentPathIndex < path.size()) {
                    BlockPos playerPos = findPlayerPos();
                    SimplifiedBlock currentNode = path.get(currentPathIndex);

                    if (playerPos.equals(currentNode.pos())) {
                        if (currentNode.isTurn() && System.currentTimeMillis() >= turnCooldownUntil) {
                            movementDirection = !movementDirection;
                            turnCooldownUntil = System.currentTimeMillis() + TURN_COOLDOWN_MS;
                        }
                        currentPathIndex++;
                    }
                }

                if (movementDirection) {
                    PlayerController.moveLeft(true);
                    PlayerController.moveRight(false);
                } else {
                    PlayerController.moveRight(true);
                    PlayerController.moveLeft(false);
                }
                break;

            case SCMR:
                break;

            default:
                break;
        }
    }
}