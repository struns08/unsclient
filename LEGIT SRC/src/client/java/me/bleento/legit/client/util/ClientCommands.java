package me.bleento.legit.client.util;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import me.bleento.legit.client.controllers.MiningController;
import me.bleento.legit.client.controllers.PlayerController;
import me.bleento.legit.client.data.ConfigManager;
import me.bleento.legit.client.render.DebugRenderer;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.stream.Collectors;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;

public class ClientCommands {

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {

        // Config commands
        dispatcher.register(
                literal("setrotationfactor")
                        .then(argument("value", DoubleArgumentType.doubleArg())
                                .executes(context -> {
                                    double value = DoubleArgumentType.getDouble(context, "value");
                                    MiningController.rotationFactor = value;
                                    return Command.SINGLE_SUCCESS;
                                }))
        );

        dispatcher.register(
                literal("setdistancefactor")
                        .then(argument("value", DoubleArgumentType.doubleArg())
                                .executes(context -> {
                                    double value = DoubleArgumentType.getDouble(context, "value");
                                    MiningController.distanceFactor = value;
                                    return Command.SINGLE_SUCCESS;
                                }))
        );
        dispatcher.register(
                literal("setdelay")
                        .then(argument("value", LongArgumentType.longArg())
                                .executes(context -> {
                                    long value = LongArgumentType.getLong(context, "value");
                                    MiningController.delay = value;
                                    return Command.SINGLE_SUCCESS;
                                }))
        );
        dispatcher.register(
                literal("setpetswap")
                        .then(argument("value", BoolArgumentType.bool())
                                .executes(context -> {
                                    boolean value = BoolArgumentType.getBool(context, "value");
                                    MiningController.petSwap = value;
                                    return Command.SINGLE_SUCCESS;
                                }))
        );
        dispatcher.register(
                literal("setstrafe")
                        .then(argument("value", BoolArgumentType.bool())
                                .executes(context -> {
                                    boolean value = BoolArgumentType.getBool(context, "value");
                                    MiningController.shouldStrafe = value;
                                    return Command.SINGLE_SUCCESS;
                                }))
        );

        // Waypoint commands
        dispatcher.register(literal("waypoints")
                .then(literal("create")
                        .then(argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    createList(name);
                                    return Command.SINGLE_SUCCESS;
                                }))
                )
                .then(literal("add")
                        .then(argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    addPoint(name);
                                    return Command.SINGLE_SUCCESS;
                                })


                        )
                )
                .then(literal("delete")
                        .then(argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    deleteList(name);
                                    return Command.SINGLE_SUCCESS;
                                })
                        )
                )
                .then(literal("select")
                        .then(argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    selectList(name);
                                    return Command.SINGLE_SUCCESS;
                                })
                        )
                )
                .then(literal("list")
                        .executes(ctx -> {
                            listAll();
                            return Command.SINGLE_SUCCESS;
                        })
                )
        );
        // drawing
        dispatcher.register(literal("drawline")
                .then(argument("x1", DoubleArgumentType.doubleArg())
                        .then(argument("y1", DoubleArgumentType.doubleArg())
                                .then(argument("z1", DoubleArgumentType.doubleArg())
                                        .then(argument("x2", DoubleArgumentType.doubleArg())
                                                .then(argument("y2", DoubleArgumentType.doubleArg())
                                                        .then(argument("z2", DoubleArgumentType.doubleArg())
                                                                .executes(context -> {
                                                                    double x1 = DoubleArgumentType.getDouble(context,
                                                                            "x1");
                                                                    double y1 = DoubleArgumentType.getDouble(context,
                                                                            "y1");
                                                                    double z1 = DoubleArgumentType.getDouble(context,
                                                                            "z1");
                                                                    double x2 = DoubleArgumentType.getDouble(context,
                                                                            "x2");
                                                                    double y2 = DoubleArgumentType.getDouble(context,
                                                                            "y2");
                                                                    double z2 = DoubleArgumentType.getDouble(context,
                                                                            "z2");

                                                                    DebugRenderer.addLine(
                                                                            new Vec3d(x1, y1, z1),
                                                                            new Vec3d(x2, y2, z2));
                                                                    context.getSource()
                                                                            .sendFeedback(Text.literal("Line added!"));
                                                                    return 1;
                                                                }))))))));

        dispatcher.register(literal("clearlines").executes(context -> {
            DebugRenderer.clear();
            context.getSource().sendFeedback(Text.literal("Lines cleared!"));
            return 1;
        }));
        dispatcher.register(literal("notification")
                .then(literal("test")
                        .executes(context -> {
                            NotificationManager.show("Test successful", 2);
                            return Command.SINGLE_SUCCESS;
                        })
                )
        );
    }

    // --- Waypoint helper methods ---
    private static void createList(String name) {
        if (WaypointManager.get(name) != null) {
            PlayerController.echo("Waypoint list already exists: " + name);
            return;
        }
        ConfigManager.save();
        PlayerController.echo("Created waypoint list: " + name);
    }

    private static void addPoint(String name) {
        var list = WaypointManager.get(name);
        if (list == null) {
            PlayerController.echo("Waypoint list does not exist: " + name);
            return;
        }
        list.addPoint();
        ConfigManager.save();
        PlayerController.echo("Added point to list: " + name);
    }

    private static void deleteList(String name) {
        if (WaypointManager.get(name) == null) {
            PlayerController.echo("Waypoint list does not exist: " + name);
            return;
        }
        WaypointManager.delete(name);
        ConfigManager.save();
        PlayerController.echo("Deleted waypoint list: " + name);
    }

    private static void selectList(String name) {
        if (WaypointManager.get(name) == null) {
            PlayerController.echo("Waypoint list does not exist: " + name);
            return;
        }
        MiningController.setCurrentPath(name);
        PlayerController.echo("Selected waypoint list: " + name);
    }

    private static void listAll() {
        List<WaypointList> lists = WaypointManager.getAll().stream().collect(Collectors.toList());
        if (lists.isEmpty()) {
            PlayerController.echo("No waypoint lists available.");
            return;
        }
        PlayerController.echo("Waypoint lists: " + lists.stream().map(WaypointList::name).collect(Collectors.joining(", ")));
    }
}
