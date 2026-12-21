package me.bleento.legit.client.util;

import me.bleento.legit.client.controllers.MiningController;
import me.bleento.legit.client.controllers.PlayerController;
import java.util.List;

public record WaypointList(String name) {

    public List<Point> getPoints() {
        return MiningController.waypoints.get(name);
    }

    public void addPoint() {
        List<Point> points = getPoints();
        if (points != null && PlayerController.minecraftClient.player != null) {
            points.add(new Point(PlayerController.minecraftClient.player.getX(), PlayerController.minecraftClient.player.getZ()));
        }
    }

    public void addPoint(double x, double z) {
        List<Point> points = getPoints();
        if (points != null) {
            points.add(new Point(x, z));
        }
    }
}