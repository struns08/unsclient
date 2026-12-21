package me.bleento.legit.client.util;

import me.bleento.legit.client.controllers.MiningController;
import java.util.ArrayList;
import java.util.Collection;
import java.util.stream.Collectors;

public final class WaypointManager {

    private WaypointManager() {}

    public static WaypointList create(String name) {
        if (MiningController.waypoints.containsKey(name)) {
            return new WaypointList(name); // Return existing wrapper
        }
        MiningController.waypoints.put(name, new ArrayList<>());
        return new WaypointList(name);
    }

    public static WaypointList get(String name) {
        if (!MiningController.waypoints.containsKey(name)) return null;
        return new WaypointList(name);
    }

    public static Collection<WaypointList> getAll() {
        return MiningController.waypoints.keySet().stream()
                .map(WaypointList::new)
                .collect(Collectors.toList());
    }

    public static void delete(String name) {
        MiningController.waypoints.remove(name);
    }

    public static void clear() {
        MiningController.waypoints.clear();
    }
}