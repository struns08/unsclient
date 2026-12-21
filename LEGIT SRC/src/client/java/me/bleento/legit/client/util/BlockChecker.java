package me.bleento.legit.client.util;

import me.bleento.legit.client.controllers.PlayerController;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class BlockChecker {

    public static final BlockChecker INSTANCE = new BlockChecker();

    private boolean isBlockSolid(BlockPos pos) {
        ClientWorld world = PlayerController.minecraftClient.world;
        if (world == null) return false;
        var state = world.getBlockState(pos);
        return !state.isAir() && !state.getFluidState().isIn(FluidTags.WATER);
    }

    public boolean checkFrontBlock() {
        ClientPlayerEntity player = PlayerController.minecraftClient.player;
        if (player == null) return false;
        BlockPos pos = player.getBlockPos();
        Direction facing = player.getHorizontalFacing();
        return isBlockSolid(pos.offset(facing));
    }
    public boolean checkBackBlock() {
        ClientPlayerEntity player = PlayerController.minecraftClient.player;
        if (player == null) return false;
        BlockPos pos = player.getBlockPos();
        Direction facing = player.getHorizontalFacing();
        return isBlockSolid(pos.offset(facing.getOpposite()));
    }
    public boolean checkLeftBlock() {
        ClientPlayerEntity player = PlayerController.minecraftClient.player;
        if (player == null) return false;
        BlockPos pos = player.getBlockPos();
        Direction facing = player.getHorizontalFacing();
        return isBlockSolid(pos.offset(facing.rotateYCounterclockwise()));
    }
    public boolean checkRightBlock() {
        ClientPlayerEntity player = PlayerController.minecraftClient.player;
        if (player == null) return false;
        BlockPos pos = player.getBlockPos();
        Direction facing = player.getHorizontalFacing();
        return isBlockSolid(pos.offset(facing.rotateYClockwise()));
    }
}
