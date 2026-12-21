package me.bleento.legit.client.util;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Block;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

public class Targeted implements ClientModInitializer {

    private Entity lastTargetedEntity = null; // da ne spamuje chat za entitete
    private BlockPos lastTargetedBlock = null; // da ne spamuje chat za blokove

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null) {
                detectEntity(client);
                detectBlock(client);
            }
        });
    }

    private void detectEntity(MinecraftClient client) {
        Entity targeted = client.targetedEntity;

        if (targeted != null && targeted != lastTargetedEntity) {
            lastTargetedEntity = targeted;
            double x = targeted.getX();
            double y = targeted.getY();
            double z = targeted.getZ();
            sendMessage(client.player, "Targeted Entity: " + targeted.getName().getString() +
                    " at [" + x + ", " + y + ", " + z + "]");
        } else if (targeted == null) {
            lastTargetedEntity = null;
        }
    }

    private void detectBlock(MinecraftClient client) {
        HitResult hitResult = client.crosshairTarget;

        if (hitResult instanceof BlockHitResult blockHit) {
            BlockPos pos = blockHit.getBlockPos();
            if (!pos.equals(lastTargetedBlock)) {
                lastTargetedBlock = pos;
                Block block = client.world.getBlockState(pos).getBlock();
                sendMessage(client.player, "Targeted Block: " + block.getName().getString() +
                        " at [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]");
            }
        } else {
            lastTargetedBlock = null;
        }
    }

    private void sendMessage(ClientPlayerEntity player, String message) {
        player.sendMessage(Text.literal(message), false); // false = samo lokalni chat
    }
}
