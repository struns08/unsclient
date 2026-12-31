package dev.uns.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

public final class HeldItemVisuals {
    public static final int MIN_SWING_SPEED = 5;
    private record VisualSwing(LivingEntity player, InteractionHand hand, Item item, int slot,
                               LivingEntity.SwingDescription description, SwingTiming timing) {
        boolean matches(LivingEntity player, InteractionHand hand, Item item, int slot) {
            return this.player == player && this.hand == hand && this.item == item && this.slot == slot;
        }
    }
    private static volatile VisualSwing swing;
    private static final MiningSwingTarget miningTarget=new MiningSwingTarget();
    private static int miningRestartTick=Integer.MIN_VALUE,manualRestartTick=Integer.MIN_VALUE;
    public static boolean enabled() {return UnsClient.STATS.flag("heldItemVisuals",false);}
    public static void transform(PoseStack pose, InteractionHand hand) {
        if(hand != InteractionHand.MAIN_HAND || !enabled()) return;
        pose.translate(offset("heldItemMainX"), offset("heldItemMainY"), offset("heldItemMainZ"));
    }
    public static void scale(PoseStack pose, InteractionHand hand) {
        if(hand != InteractionHand.MAIN_HAND || !enabled()) return;
        float scale = Math.max(25, UnsClient.STATS.option("heldItemMainSize", 100, 151)) / 100f;
        pose.scale(scale, scale, scale);
    }
    private static float offset(String key) {return (UnsClient.STATS.option(key, 100, 201) - 100) / 100f;}
    public static int swingSpeed() {
        return Math.max(MIN_SWING_SPEED, UnsClient.STATS.option("heldItemSwingSpeed", 100, 301));
    }
    public static int animationCutoff() {
        return Math.max(1, UnsClient.STATS.option("heldItemAnimationCutoff", 100, 101));
    }
    public static boolean resetOnClick() {
        return UnsClient.STATS.flag("heldItemResetOnClick",false);
    }
    public static void onMiningBlock(BlockPos pos) {
        if (!enabled() || !resetOnClick()) {
            clearMiningBlock();
            return;
        }
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        if (miningTarget.begin(client.level,client.player,pos.asLong(),client.player.getInventory().getSelectedSlot(),client.player.getMainHandItem().getItem())) {
            if(restartMainHand()) miningRestartTick=client.player.tickCount;
        }
    }
    public static void clearMiningBlock() {
        miningTarget.clear();
    }
    static void resetSettings() {
        var stats=UnsClient.STATS;
        for(String setting:new String[]{"Size","X","Y","Z"})
            stats.setOption("heldItemMain"+setting,100);
        stats.setOption("heldItemSwingSpeed",100);
        stats.setOption("heldItemAnimationCutoff",100);
        stats.setFlag("heldItemResetOnClick",false);
    }
    // Restart for a fresh attack press or an accepted change of mining target.
    public static void onAttackClick() {
        if (!enabled() || !resetOnClick()) return;
        var player = Minecraft.getInstance().player;
        if (player == null || player.isHandsBusy() || player.isSpectator()) return;
        // startDestroyBlock and this physical click belong to the same stroke.
        if(miningRestartTick==player.tickCount && currentSwing(InteractionHand.MAIN_HAND)!=null){miningRestartTick=Integer.MIN_VALUE;return;}
        restartMainHand();
    }
    private static boolean restartMainHand(){
        var player=Minecraft.getInstance().player;
        if(player==null || player.isHandsBusy() || player.isSpectator())return false;
        var stack=player.getMainHandItem();var animation=stack.getAttackAnimation();
        if(animation.duration()<=0)return false;
        swing=new VisualSwing(player,InteractionHand.MAIN_HAND,stack.getItem(),player.getInventory().getSelectedSlot(),
            new LivingEntity.SwingDescription(InteractionHand.MAIN_HAND,animation,animation.duration()),
            SwingTiming.start(System.nanoTime(),animation.duration(),swingSpeed(),animationCutoff()));
        manualRestartTick=player.tickCount;return true;
    }
    public static void startSwing(LivingEntity entity, InteractionHand hand, SwingAnimation animation, boolean accepted) {
        var player = Minecraft.getInstance().player;
        if (player == null || player != entity || !enabled() || animation.duration() <= 0) return;
        int cutoff = animationCutoff();
        if (!accepted && cutoff == 100) return;
        ItemStack itemStack = player.getItemInHand(hand);
        Item item = itemStack.getItem();
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : -1;
        long now = System.nanoTime();
        VisualSwing previous = swing;
        boolean sameSwing = previous != null && previous.matches(player, hand, item, slot)
                && previous.description().animation().equals(animation);
        // Vanilla can reject a repeat during the first half of a swing. Only buffer it
        // for an existing local animation, without changing the actual attack.
        if (!accepted && !sameSwing) return;
        // Vanilla's matching swing call immediately follows the visual reset. Do
        // not let it queue an extra stroke or overwrite the freshly reset phase.
        if(sameSwing && resetOnClick() && hand==InteractionHand.MAIN_HAND && manualRestartTick==player.tickCount)return;
        if (sameSwing && !previous.timing().finished(now)) {
            SwingTiming next = previous.timing().repeat(now);
            if (next != previous.timing()) {
                swing = new VisualSwing(entity, hand, item, slot, previous.description(), next);
            }
            return;
        }
        swing = new VisualSwing(entity, hand, item, slot,
                new LivingEntity.SwingDescription(hand, animation, animation.duration()),
                SwingTiming.start(now, animation.duration(), swingSpeed(), cutoff));
    }
    static void tick() {
        var client = Minecraft.getInstance();
        if (!enabled() || !resetOnClick() || !miningTarget.belongsTo(client.level,client.player) || client.gui.screen() != null
            || !client.options.keyAttack.isDown()) clearMiningBlock();
        VisualSwing current = swing;
        if (current == null) return;
        // Suppress the vanilla tail until it ends, even after a short visual swing.
        if (currentSwing(current.hand()) == null
                || (current.timing().finished(System.nanoTime()) && !current.player().isSwinging())) {
            swing = null;
        }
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
        return current == null ? vanilla : current.timing().progress(System.nanoTime());
    }
    public static LivingEntity.SwingDescription swingDescription(InteractionHand hand, LivingEntity.SwingDescription vanilla) {
        VisualSwing current = currentSwing(hand);
        if (current == null) return vanilla;
        return current.timing().finished(System.nanoTime()) ? null : current.description();
    }
    private HeldItemVisuals() {}
}
