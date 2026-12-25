// Adapted from Skyblocker (LGPL-3.0-or-later), see THIRD_PARTY_NOTICES.md.
package dev.uns.client.dungeon;
import dev.uns.client.DungeonTools;

import java.util.Objects;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class SimonSays {
	private static final AABB BOARD_AREA = AABB.encapsulatingFullBlocks(new BlockPos(111, 123, 92), new BlockPos(111, 120, 95));
	private static final AABB BUTTONS_AREA = AABB.encapsulatingFullBlocks(new BlockPos(110, 123, 92), new BlockPos(110, 120, 95));
	private static final BlockPos START_BUTTON = new BlockPos(110, 121, 91);
	private static final float[] GREEN = PrimitiveCollector.getFloatComponents(DyeColor.LIME);
	private static final float[] YELLOW = PrimitiveCollector.getFloatComponents(DyeColor.YELLOW);
	private static final java.util.Set<BlockPos> CLICKED_BUTTONS = new java.util.HashSet<>();
	// This MUST be an array list since this is meant to track the order in which the buttons must be clicked by the player.
	// Do not change this to use another class (especially one that does not maintain exact insertion order).
	private static final ObjectList<BlockPos> SIMON_PATTERN = new ObjectArrayList<>();

	public static void init() {
		UseBlockCallback.EVENT.register(SimonSays::onBlockInteract);
		ClientPlayConnectionEvents.JOIN.register((_, _, _) -> reset());

	}

	//When another player is pressing the buttons hypixel doesnt send block or block state updates
	//so you can't see it which means the solver can only count the buttons you press yourself
	private static InteractionResult onBlockInteract(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
		if (shouldProcess()) {
			BlockPos pos = hitResult.getBlockPos();
			Block block = world.getBlockState(pos).getBlock();

			if (block.equals(Blocks.STONE_BUTTON)) {
				if (BUTTONS_AREA.contains(Vec3.atLowerCornerOf(pos))) {
					CLICKED_BUTTONS.add(pos.immutable()); //Copy just in case it becomes mutable in the future
				} else if (pos.equals(START_BUTTON)) {
					reset();
				}
			}
		}

		//This could also be used to cancel incorrect clicks in the future
		return InteractionResult.PASS;
	}

	//If the player goes out of the range required to receive block/chunk updates then their solver won't detect stuff but that
	//doesn't matter because if they're doing pre-4 or something they won't be doing the ss, and if they end up needing to they can
	//just reset it or have the other person finish the current sequence first then let them do it.
	static void onBlockUpdate(BlockPos pos, BlockState oldState, BlockState newState) {
		if (shouldProcess()) {
			Vec3 posVec = Vec3.atLowerCornerOf(pos);
			Block newBlock = newState.getBlock();

			if (BOARD_AREA.contains(posVec) && newBlock.equals(Blocks.OBSIDIAN) && oldState != null && oldState.getBlock().equals(Blocks.SEA_LANTERN)) {
				SIMON_PATTERN.add(pos.immutable()); //Convert to immutable because chunk delta updates use the mutable variant
			} else if (BUTTONS_AREA.contains(posVec) && newBlock.equals(Blocks.AIR)) {
				//Upon reaching the showing of the next sequence we need to reset the state so that we don't show old data
				//Otherwise, the nextIndex will go beyond 5 and that can cause bugs, it also helps with the other case noted above
				reset();
			}
		}
	}

	static void extractRendering(PrimitiveCollector collector) {
		if (shouldProcess()) {
			int buttonsRendered = 0;

			for (BlockPos pos : SIMON_PATTERN) {
				//Offset to west (x - 1) to get the position of the button from the sea lantern block
				BlockPos buttonPos = pos.west();
				ClientLevel world = Objects.requireNonNull(Minecraft.getInstance().level); //Should never be null here
				BlockState state = world.getBlockState(buttonPos);

				//If the button hasn't been clicked yet
				//Also don't do anything if the button isn't there which means the device is showing the sequence
				if (!CLICKED_BUTTONS.contains(buttonPos) && state.getBlock().equals(Blocks.STONE_BUTTON)) {
					AABB outline = PrimitiveCollector.getBlockBoundingBox(world, state, buttonPos);

					if (outline != null) {
						float[] colour = buttonsRendered == 0 ? GREEN : YELLOW;

						collector.submitFilledBox(outline, colour, 0.5f, true);
						collector.submitOutlinedBox(outline, colour, 5f, true);

						if (++buttonsRendered == 2) return;
					}
				}
			}
		}
	}

	private static boolean shouldProcess() {
		return DungeonTools.on("devices.solveSimonSays") &&
				DungeonManager.active() && DungeonManager.isInBoss() && DungeonManager.floor7();
	}

	static void reset() {
		CLICKED_BUTTONS.clear();
		SIMON_PATTERN.clear();
	}
}
