package dev.uns.client.dungeon;

import java.util.*;
import net.minecraft.client.Minecraft;

abstract class DungeonPuzzle {
    static final List<DungeonPuzzle> ALL=new ArrayList<>();
    private final Set<String> rooms;
    final String puzzleName;

    DungeonPuzzle(String name,String... roomNames) {
        puzzleName=name;rooms=Set.of(roomNames);ALL.add(this);
    }
    static void initSolvers() {
        ThreeWeirdos.init();DungeonBlaze.init();CreeperBeams.init();Trivia.init();TicTacToe.init();
        WaterboardOneFlow.init();WaterboardPreviewer.init();IcePath.init();IceFill.init();Boulder.init();
        Objects.requireNonNull(TeleportMaze.INSTANCE);
        ArrowAlign.init();LightsOn.init();TargetPractice.init();SimonSays.init();
    }
    boolean shouldSolve() {
        Room room=DungeonManager.getCurrentRoom();
        return DungeonManager.active() && room!=null && rooms.contains(room.getName());
    }
    abstract void tick(Minecraft mc);
    abstract void extractRendering(PrimitiveCollector collector);
    void reset() {}
}
