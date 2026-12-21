package me.bleento.legit.client.controllers;

import me.bleento.legit.client.util.BlockChecker;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public class GardenController {

    private enum Direction {LEFT, RIGHT}
    private long lastSwitch = System.currentTimeMillis();
    private static Direction direction = Direction.LEFT;

    public boolean SShape(){
        float yaw = PlayerController.minecraftClient.player.getYaw();

    if(yaw > -45 && yaw < 45) CameraController.smoothLook(0.0f, -59.0f);
        else if(yaw > 45 && yaw < 135) CameraController.smoothLook(90.0f, -59.0f);
        else if(yaw > -135 && yaw < -45) CameraController.smoothLook(-90.0f, -59.0f);
        else CameraController.smoothLook(180.0f, -59.0f);

        PlayerController.moveForward(true);
        PlayerController.moveLeft(true);
        PlayerController.attack(true);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (direction == Direction.LEFT)
            {
                PlayerController.moveLeft(true);
                if (BlockChecker.INSTANCE.checkLeftBlock())
                {
                    if (lastSwitch == 0) lastSwitch = System.currentTimeMillis();
                    if (System.currentTimeMillis() - lastSwitch >= 300)
                    {
                        PlayerController.moveLeft(false);
                        direction = Direction.RIGHT;
                        lastSwitch = 0;
                    }
                }
                else lastSwitch = 0;
            }
            else
            {
                PlayerController.moveRight(true);
                if (BlockChecker.INSTANCE.checkRightBlock())
                {
                    if (lastSwitch == 0) lastSwitch = System.currentTimeMillis();
                    if (System.currentTimeMillis() - lastSwitch >= 300)
                    {
                        PlayerController.moveRight(false);
                        direction = Direction.LEFT;
                        lastSwitch = 0;
                    }
                }
                else lastSwitch = 0;
            }
        });
        return true;
    }
}
