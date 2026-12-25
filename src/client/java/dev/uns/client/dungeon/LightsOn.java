// Adapted from Skyblocker (LGPL-3.0-or-later), see THIRD_PARTY_NOTICES.md.
package dev.uns.client.dungeon;
import dev.uns.client.DungeonTools;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

public class LightsOn {
	private static final Minecraft CLIENT = Minecraft.getInstance();
	private static final BlockPos TOP_LEFT = new BlockPos(62, 136, 142);
	private static final BlockPos TOP_RIGHT = new BlockPos(58, 136, 142);
	private static final BlockPos MIDDLE_TOP = new BlockPos(60, 135, 142);
	private static final BlockPos MIDDLE_BOTTOM = new BlockPos(60, 134, 142);
	private static final BlockPos BOTTOM_LEFT = new BlockPos(62, 133, 142);
	private static final BlockPos BOTTOM_RIGHT = new BlockPos(58, 133, 142);
	private static final BlockPos[] LEVERS = { TOP_LEFT, TOP_RIGHT, MIDDLE_TOP, MIDDLE_BOTTOM, BOTTOM_LEFT, BOTTOM_RIGHT };
	private static final float[] RED = PrimitiveCollector.getFloatComponents(DyeColor.RED);
	/**
	 * Higher than typical to ensure it stands out from redstone lamps that are off.
	 */
	private static final float ALPHA = 0.75f;

	public static void init() {

	}

	static void extractRendering(PrimitiveCollector collector) {
		if (!shouldProcess()) return;

		for (BlockPos lever : LEVERS) {
			ClientLevel world = CLIENT.level;
			BlockState state = world.getBlockState(lever);

			if (state.getBlock().equals(Blocks.LEVER) && state.hasProperty(BlockStateProperties.POWERED) && !state.getValue(BlockStateProperties.POWERED)) {
				AABB box = PrimitiveCollector.getBlockBoundingBox(world, state, lever);

				if (box != null) {
					collector.submitFilledBox(box, RED, ALPHA, false);
				}
			}
		}
	}

	private static boolean shouldProcess() {
		return DungeonTools.on("devices.solveLightsOn") && DungeonManager.active() && DungeonManager.isInBoss()
				&& DungeonManager.floor7();
	}
}
