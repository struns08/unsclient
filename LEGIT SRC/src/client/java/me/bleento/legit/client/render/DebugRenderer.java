package me.bleento.legit.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public class DebugRenderer {

    private static final List<Line> lines = new ArrayList<>();

    public static void init() {
        // Switch to BEFORE_ENTITIES as LAST/AFTER_TRANSLUCENT seemed problematic
        WorldRenderEvents.BEFORE_ENTITIES.register(DebugRenderer::render);
    }

    public static void addLine(Vec3d start, Vec3d end) {
        lines.add(new Line(start, end));
    }

    public static void clear() {
        lines.clear();
    }

    private static void render(WorldRenderContext context) {
        if (lines.isEmpty())
            return;

        // Use MinecraftClient for camera to bypass potential context method missing
        // errors
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera() == null)
            return;

        Vec3d cameraPos = client.gameRenderer.getCamera().getPos();

        // For MatrixStack, we rely on context. If it fails, we are stuck, but let's
        // hope.
        MatrixStack matrices = context.matrices();

        // Use VertexConsumerProvider which is the standard modern way
        VertexConsumerProvider consumers = context.consumers();
        if (consumers == null)
            return;

        // Get the line consumer
        VertexConsumer consumer = consumers.getBuffer(RenderLayer.getLines());

        matrices.push();
        matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        Matrix4f positionMatrix = matrices.peek().getPositionMatrix();

        for (Line line : lines) {
            consumer.vertex(positionMatrix, (float) line.start.x, (float) line.start.y, (float) line.start.z)
                    .color(255, 0, 0, 255)
                    .normal(0, 1, 0); // Normals sometimes needed

            consumer.vertex(positionMatrix, (float) line.end.x, (float) line.end.y, (float) line.end.z)
                    .color(255, 0, 0, 255)
                    .normal(0, 1, 0);
        }

        matrices.pop();
    }

    private record Line(Vec3d start, Vec3d end) {
    }
}