package dev.uns.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.SwingAnimation;

public final class HeldItemVisuals {
    public static final int MIN_SWING_SPEED = 5;
    private record VisualSwing(LivingEntity player, InteractionHand hand, Item item, int slot,
                               LivingEntity.SwingDescription description, long started, long duration) {
        boolean matches(LivingEntity player, InteractionHand hand, Item item, int slot) {
            return this.player == player && this.hand == hand && this.item == item && this.slot == slot;
        }
    }
    private static volatile VisualSwing swing;
    public static boolean enabled() {return UnsClient.STATS.flag("heldItemVisuals",false);}
    public static void transform(PoseStack pose,InteractionHand hand) {
        if(!enabled()) return;
        String key=hand==InteractionHand.MAIN_HAND?"heldItemMain":"heldItemOff";
        pose.translate(offset(key+"X"),offset(key+"Y"),offset(key+"Z"));
    }
    public static void scale(PoseStack pose,InteractionHand hand) {
        if(!enabled()) return;
        String key=hand==InteractionHand.MAIN_HAND?"heldItemMain":"heldItemOff";
        float scale=Math.max(25,UnsClient.STATS.option(key+"Size",100,151))/100f;
        pose.scale(scale,scale,scale);
    }
    private static float offset(String key) {return (UnsClient.STATS.option(key,100,201)-100)/100f;}
    public static int swingSpeed() {
        return Math.max(MIN_SWING_SPEED, UnsClient.STATS.option("heldItemSwingSpeed", 100, 301));
    }
    public static void startSwing(LivingEntity entity, InteractionHand hand, SwingAnimation animation) {
        var player = Minecraft.getInstance().player;
        if (player == null || player != entity || !enabled() || animation.duration() <= 0) return;
        Item item = player.getItemInHand(hand).getItem();
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : -1;
        long now = System.nanoTime();
        VisualSwing previous = swing;
        if (previous != null && previous.matches(player, hand, item, slot)
            && now - previous.started() < previous.duration()) return;
        long duration = Math.round(animation.duration() * 50_000_000d * 100 / swingSpeed());
        swing = new VisualSwing(entity, hand, item, slot,
            new LivingEntity.SwingDescription(hand, animation, animation.duration()), now, duration);
    }
    private static VisualSwing currentSwing(InteractionHand hand) {
        var player = Minecraft.getInstance().player;
        VisualSwing current = swing;
        if (current == null || player == null || !enabled()) return null;
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : -1;
        return current.matches(player, hand, player.getItemInHand(hand).getItem(), slot) ? current : null;
    }
    public static float swingProgress(InteractionHand hand, float vanilla) {
        VisualSwing current = currentSwing(hand);
        if (current == null) return vanilla;
        long elapsed = System.nanoTime() - current.started();
        return elapsed < current.duration() ? Math.clamp(elapsed / (float)current.duration(), 0f, 1f) : 0f;
    }
    public static LivingEntity.SwingDescription swingDescription(InteractionHand hand, LivingEntity.SwingDescription vanilla) {
        VisualSwing current = currentSwing(hand);
        return current == null ? vanilla : current.description();
    }
    private HeldItemVisuals() {}
}
