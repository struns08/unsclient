// Adapted from Skyblocker (LGPL-3.0-or-later), see THIRD_PARTY_NOTICES.md.
package dev.uns.client.dungeon;
import dev.uns.client.DungeonTools;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

public class ThreeWeirdos extends DungeonPuzzle {
	@SuppressWarnings("unused")
	private static final ThreeWeirdos INSTANCE = new ThreeWeirdos();
	protected static final Pattern PATTERN = Pattern.compile("^\\[NPC] ([A-Z][a-z]+): (?:The reward is(?: not in my chest!|n't in any of our chests\\.)|My chest (?:doesn't have the reward\\. We are all telling the truth\\.|has the reward and I'm telling the truth!)|At least one of them is lying, and the reward is not in [A-Z][a-z]+'s chest!|Both of them are telling the truth\\. Also, [A-Z][a-z]+ has the reward in their chest!)$");
	private static final float[] GREEN_COLOR_COMPONENTS = new float[]{0, 1, 0};
	private static BlockPos pos;
	static AABB boundingBox;

	private ThreeWeirdos() {
		super("three-weirdos", "three-chests");
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			ClientLevel world = Minecraft.getInstance().level;
			if (overlay || !shouldSolve() || !DungeonTools.on("puzzleSolvers.solveThreeWeirdos") || world == null || !DungeonManager.isCurrentRoomMatched()) return true;

			Matcher matcher = PATTERN.matcher(ChatFormatting.stripFormatting(message.getString()));
			if (!matcher.matches()) return true;
			String name = matcher.group(1);
			Room room = DungeonManager.getCurrentRoom();
			if (room == null || !room.isMatched()) return true;

			checkForNPC(world, room, new BlockPos(13, 69, 24), name);
			checkForNPC(world, room, new BlockPos(15, 69, 25), name);
			checkForNPC(world, room, new BlockPos(17, 69, 24), name);

			return true;
		});
		UseBlockCallback.EVENT.register((_, _, _, blockHitResult) -> {
			if (blockHitResult.getType() == HitResult.Type.BLOCK && blockHitResult.getBlockPos().equals(pos)) {
				pos = null;
			}
			return InteractionResult.PASS;
		});
	}

	public static void init() {
	}

	private void checkForNPC(ClientLevel world, Room room, BlockPos relative, String name) {
		BlockPos npcPos = room.relativeToActual(relative);
		List<ArmorStand> npcs = world.getEntitiesOfClass(
				ArmorStand.class,
				AABB.encapsulatingFullBlocks(npcPos, npcPos),
				entity -> entity.getName().getString().equals(name)
		);
		if (!npcs.isEmpty()) {
			pos = room.relativeToActual(relative.offset(1, 0, 0));
			boundingBox = PrimitiveCollector.getBlockBoundingBox(world, pos);
		}
	}

	@Override
	public void tick(Minecraft client) {}

	@Override
	public void extractRendering(PrimitiveCollector collector) {
		if (shouldSolve() && boundingBox != null) {
			collector.submitFilledBox(boundingBox, GREEN_COLOR_COMPONENTS, 0.5f, false);
		}
	}

	@Override
	public void reset() {
		super.reset();
		pos = null;
	}
}
