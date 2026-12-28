package dev.uns.client;

import java.util.Set;
import java.util.HashSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Pickobulus block lists adapted from Skyblocker PickobulusHelper (LGPL-3.0). */
final class MiningPreviewBlocks {
    enum Scope {REGENERATING,HOLLOWS,TUNNELS,MINESHAFT}
    private static final Set<Block> GLASS=new HashSet<>();
    private static final Set<Block> REGENERATING=Set.of(
        Blocks.STONE,Blocks.COBBLESTONE,Blocks.POLISHED_DIORITE,Blocks.PRISMARINE,Blocks.PRISMARINE_BRICKS,Blocks.DARK_PRISMARINE,
        Blocks.DYED_TERRACOTTA.cyan(),Blocks.WOOL.lightBlue(),Blocks.WOOL.gray(),Blocks.RAW_COPPER_BLOCK,Blocks.RAW_IRON_BLOCK,Blocks.RAW_GOLD_BLOCK,
        Blocks.LAPIS_BLOCK,Blocks.GOLD_BLOCK,Blocks.IRON_BLOCK,Blocks.DIAMOND_BLOCK,Blocks.EMERALD_BLOCK,Blocks.REDSTONE_BLOCK,Blocks.COAL_BLOCK,Blocks.QUARTZ_BLOCK,
        Blocks.COPPER_ORE,Blocks.GOLD_ORE,Blocks.IRON_ORE,Blocks.COAL_ORE,Blocks.LAPIS_ORE,Blocks.REDSTONE_ORE,Blocks.DIAMOND_ORE,Blocks.EMERALD_ORE,Blocks.NETHER_QUARTZ_ORE,
        Blocks.NETHERRACK,Blocks.GLOWSTONE,Blocks.OBSIDIAN,Blocks.END_STONE);
    private static final Set<Block> MITHRIL=Set.of(Blocks.PRISMARINE,Blocks.PRISMARINE_BRICKS,Blocks.DARK_PRISMARINE,Blocks.WOOL.lightBlue(),Blocks.WOOL.gray(),Blocks.DYED_TERRACOTTA.cyan());
    private static final Set<Block> UMBER=Set.of(Blocks.DYED_TERRACOTTA.brown(),Blocks.TERRACOTTA,Blocks.SMOOTH_RED_SANDSTONE);
    private static final Set<Block> TUNGSTEN=Set.of(Blocks.INFESTED_COBBLESTONE,Blocks.CLAY);
    static {GLASS.addAll(Blocks.STAINED_GLASS.asList());GLASS.addAll(Blocks.STAINED_GLASS_PANE.asList());}
    static int pickobulus(BlockState state,Scope scope) {
        if(state.isAir()) return MiningPreviewRules.AIR;
        if(state.is(Blocks.BEDROCK)) return MiningPreviewRules.SOLID;
        if(scope==Scope.HOLLOWS || scope==Scope.MINESHAFT) return MiningPreviewRules.BREAK;
        var block=state.getBlock();
        if(scope==Scope.REGENERATING) return REGENERATING.contains(block)||GLASS.contains(block)?MiningPreviewRules.REGENERATE:MiningPreviewRules.SOLID;
        if(block==Blocks.PACKED_ICE || GLASS.contains(block)) return MiningPreviewRules.BREAK;
        if(block==Blocks.POLISHED_DIORITE || block==Blocks.INFESTED_STONE || block==Blocks.CARPET.lightGray()
            || MITHRIL.contains(block) || UMBER.contains(block) || TUNGSTEN.contains(block)) return MiningPreviewRules.REGENERATE;
        return MiningPreviewRules.SOLID;
    }
    static String family(BlockState state) {
        var b=state.getBlock();
        if(MITHRIL.contains(b)) return "Mithril";
        if(UMBER.contains(b)) return "Umber";
        if(TUNGSTEN.contains(b)) return "Tungsten";
        if(b==Blocks.POLISHED_DIORITE) return "Titanium";
        if(b==Blocks.STONE || b==Blocks.INFESTED_STONE || b==Blocks.CARPET.lightGray()) return "Hard Stone";
        if(b==Blocks.PACKED_ICE) return "Glacite";
        if(b==Blocks.COAL_ORE || b==Blocks.DEEPSLATE_COAL_ORE || b==Blocks.COAL_BLOCK) return "Coal";
        if(b==Blocks.COPPER_ORE || b==Blocks.DEEPSLATE_COPPER_ORE || b==Blocks.RAW_COPPER_BLOCK || b==Blocks.COPPER_BLOCK.weathering().unaffected()) return "Copper";
        if(b==Blocks.IRON_ORE || b==Blocks.DEEPSLATE_IRON_ORE || b==Blocks.RAW_IRON_BLOCK || b==Blocks.IRON_BLOCK) return "Iron";
        if(b==Blocks.GOLD_ORE || b==Blocks.DEEPSLATE_GOLD_ORE || b==Blocks.RAW_GOLD_BLOCK || b==Blocks.GOLD_BLOCK || b==Blocks.NETHER_GOLD_ORE) return "Gold";
        if(b==Blocks.LAPIS_ORE || b==Blocks.DEEPSLATE_LAPIS_ORE || b==Blocks.LAPIS_BLOCK) return "Lapis";
        if(b==Blocks.REDSTONE_ORE || b==Blocks.DEEPSLATE_REDSTONE_ORE || b==Blocks.REDSTONE_BLOCK) return "Redstone";
        if(b==Blocks.DIAMOND_ORE || b==Blocks.DEEPSLATE_DIAMOND_ORE || b==Blocks.DIAMOND_BLOCK) return "Diamond";
        if(b==Blocks.EMERALD_ORE || b==Blocks.DEEPSLATE_EMERALD_ORE || b==Blocks.EMERALD_BLOCK) return "Emerald";
        if(b==Blocks.NETHER_QUARTZ_ORE || b==Blocks.QUARTZ_BLOCK) return "Quartz";
        if(b==Blocks.COBBLESTONE || b==Blocks.NETHERRACK || b==Blocks.GLOWSTONE || b==Blocks.OBSIDIAN || b==Blocks.END_STONE
            || b==Blocks.SAND || b==Blocks.RED_SAND || b==Blocks.GRAVEL || b==Blocks.MYCELIUM || b==Blocks.ICE) return b.getDescriptionId();
        // Gemstones use a separate Gemstone Spread stat and are not Mining Spread targets.
        return "";
    }
    private MiningPreviewBlocks() {}
}
