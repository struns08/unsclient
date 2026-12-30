package dev.uns.client;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import static dev.uns.client.MiningPreviewRules.*;

/** Verifies the real preview algorithms and source-derived block rules, without joining a server. */
public final class MiningPreviewVerification {
    private static int checks;
    private static final BlockPos CENTER=new BlockPos(0,64,0);
    private static void equal(Object actual,Object expected,String why) {
        checks++;if(!Objects.equals(actual,expected)) throw new AssertionError(why+": expected "+expected+", got "+actual);
    }
    public static void main(String[] args) {
        equal(pickobulus(CENTER,p->AIR).size(),0,"empty volume");
        equal(pickobulus(CENTER,p->SOLID).size(),0,"fully enclosed volume");
        equal(pickobulus(CENTER,p->p.equals(CENTER)?REGENERATE:AIR),List.of(CENTER),"single exposed ore");
        var breakCube=pickobulus(CENTER,p->inside(p)?BREAK:AIR);
        equal(breakCube.size(),216,"removed blocks expose later blocks in the 6-cube");
        equal(new HashSet<>(breakCube).size(),216,"no duplicate predicted blocks");
        for(var block:breakCube) equal(inside(block),true,"all outputs within -3..+2 volume");
        equal(pickobulus(CENTER,p->inside(p)?REGENERATE:AIR).size(),152,"regenerating blocks expose only the outer shell");
        for(int axis=0;axis<3;axis++) for(int offset:new int[]{-4,-3,2,3}) {
            int a=axis;
            BlockPos block=CENTER.offset(a==0?offset:0,a==1?offset:0,a==2?offset:0);
            equal(pickobulus(CENTER,p->p.equals(block)?BREAK:AIR).contains(block),offset>=-3 && offset<=2,"boundary axis "+axis+" offset "+offset);
        }
        // Same cavity, different Z order: positive-side cavities cannot expose already-scanned blocks.
        equal(pickobulus(CENTER,p->p.getX()==0 && p.getY()==64 && p.getZ()>=-3 && p.getZ()<=2?BREAK:p.getX()==0 && p.getY()==64 && p.getZ()==-4?AIR:SOLID).size(),6,"negative-Z exposure propagates forward");
        equal(pickobulus(CENTER,p->p.getX()==0 && p.getY()==64 && p.getZ()>=-3 && p.getZ()<=2?BREAK:p.getX()==0 && p.getY()==64 && p.getZ()==3?AIR:SOLID).size(),1,"positive-Z cavity does not revisit earlier blocks");
        equal(pickobulus(CENTER,p->p.getX()==0 && p.getY()==64 && p.getZ()>=-3 && p.getZ()<=2?REGENERATE:p.getX()==0 && p.getY()==64 && p.getZ()==-4?AIR:SOLID).size(),1,"regenerating ore does not propagate exposure");
        int[] balls={0,6,24,62,128};
        for(int depth=1;depth<=4;depth++) {
            var result=spread(CENTER,depth,128,p->true);
            equal(result.blocks().size(),balls[depth],"connected Manhattan volume depth "+depth);
            equal(result.limited(),false,"complete volume not capped");
            equal(result.blocks().contains(CENTER),false,"primary block is separate from spread");
            equal(new HashSet<>(result.blocks()).size(),result.blocks().size(),"no duplicate spread blocks");
        }
        equal(spread(CENTER,4,64,p->true).blocks().size(),64,"render cap enforced");
        equal(spread(CENTER,4,64,p->true).limited(),true,"capped preview labeled");
        equal(spread(CENTER,4,128,p->false).blocks().size(),0,"no eligible neighbors");
        equal(spread(CENTER,4,128,p->p.equals(CENTER.offset(2,0,0))).blocks().size(),0,"cannot jump across air or another resource");
        equal(spread(CENTER,4,128,p->p.equals(CENTER.offset(1,1,0))).blocks().size(),0,"cannot jump diagonally");
        equal(spread(CENTER,1,128,p->p.getY()>=CENTER.getY()).blocks().size(),5,"foot-protection candidate filter");
        equal(spread(CENTER,0,0,p->true).blocks().size(),1,"invalid depth/limit safely bounded");

        var cache=new SpreadPreviewCache();long now=1_000_000_000L;
        equal(cache.needsRefresh(CENTER,"settings",now),true,"initial preview requires rebuild");
        cache.rebuilt(CENTER,"settings",now);
        equal(cache.needsRefresh(CENTER,"settings",now+1),false,"unchanged frame reuses candidate calculation");
        equal(cache.needsRefresh(CENTER.offset(1,0,0),"settings",now+1),true,"new crosshair block updates without waiting for a tick");
        equal(cache.needsRefresh(CENTER,"other family",now+1),true,"same-position resource changes update immediately");
        cache.changed(CENTER.offset(1,0,0));
        equal(cache.needsRefresh(CENTER,"settings",now+1),true,"a mined neighbor invalidates the preview");
        for(int i=0;i<100;i++) cache.changed(CENTER.offset(1,0,0));
        cache.rebuilt(CENTER,"settings",now+1);
        equal(cache.needsRefresh(CENTER,"settings",now+2),false,"block-update burst coalesces into one rebuild");
        cache.changed(CENTER.offset(4,0,0));
        equal(cache.needsRefresh(CENTER,"settings",now+2),true,"maximum depth candidate change invalidates");
        cache.rebuilt(CENTER,"settings",now+2);
        cache.changed(CENTER.offset(5,0,0));
        equal(cache.needsRefresh(CENTER,"settings",now+3),false,"unrelated world changes do not force rebuilding");
        equal(cache.needsRefresh(CENTER,"settings",now+100_000_002),true,"fallback catches other world changes within 100ms");
        cache.clear();
        equal(cache.needsRefresh(CENTER,"settings",now+3),true,"world/menu reset invalidates identical coordinates");
        var mutable=CENTER.mutable();cache.rebuilt(mutable,"settings",now);mutable.move(3,0,0);
        equal(cache.needsRefresh(CENTER,"settings",now+1),false,"cache retains an immutable target coordinate");
        var vein=new HashSet<BlockPos>(List.of(CENTER,CENTER.offset(1,0,0),CENTER.offset(2,0,0)));
        equal(spread(CENTER,4,128,vein::contains).blocks().size(),2,"connected vein initially highlighted");
        vein.remove(CENTER.offset(1,0,0));cache.changed(CENTER.offset(1,0,0));
        equal(cache.needsRefresh(CENTER,"settings",now+1),true,"breaking a bridge forces immediate traversal");
        equal(spread(CENTER,4,128,vein::contains).blocks().size(),0,"removed bridge clears previously connected highlights");
        cache.rebuilt(CENTER,"settings",now);cache.changed(CENTER);
        equal(cache.needsRefresh(CENTER,"settings",now+1),true,"breaking primary target invalidates highlight");

        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var regen=MiningPreviewBlocks.Scope.REGENERATING;
        var hollows=MiningPreviewBlocks.Scope.HOLLOWS;
        var tunnels=MiningPreviewBlocks.Scope.TUNNELS;
        var shaft=MiningPreviewBlocks.Scope.MINESHAFT;
        for(var scope:MiningPreviewBlocks.Scope.values()) {
            equal(MiningPreviewBlocks.pickobulus(Blocks.AIR.defaultBlockState(),scope),AIR,"air in "+scope);
            equal(MiningPreviewBlocks.pickobulus(Blocks.BEDROCK.defaultBlockState(),scope),SOLID,"bedrock in "+scope);
        }
        equal(MiningPreviewBlocks.pickobulus(Blocks.PRISMARINE.defaultBlockState(),regen),REGENERATE,"Dwarven mithril regenerates");
        equal(MiningPreviewBlocks.pickobulus(Blocks.PRISMARINE.defaultBlockState(),hollows),BREAK,"Hollows mithril is removed");
        equal(MiningPreviewBlocks.pickobulus(Blocks.PRISMARINE.defaultBlockState(),tunnels),REGENERATE,"Tunnels mithril regenerates");
        equal(MiningPreviewBlocks.pickobulus(Blocks.PACKED_ICE.defaultBlockState(),tunnels),BREAK,"Tunnels Glacite is removed");
        equal(MiningPreviewBlocks.pickobulus(Blocks.STAINED_GLASS.red().defaultBlockState(),tunnels),BREAK,"Tunnels gemstones removed");
        equal(MiningPreviewBlocks.pickobulus(Blocks.STONE.defaultBlockState(),tunnels),SOLID,"Tunnels decorative stone excluded");
        equal(MiningPreviewBlocks.pickobulus(Blocks.INFESTED_STONE.defaultBlockState(),tunnels),REGENERATE,"Tunnels hardstone accepted");
        equal(MiningPreviewBlocks.pickobulus(Blocks.INFESTED_COBBLESTONE.defaultBlockState(),tunnels),REGENERATE,"Tungsten accepted");
        equal(MiningPreviewBlocks.pickobulus(Blocks.STONE.defaultBlockState(),shaft),BREAK,"Mineshaft stone removed");
        equal(MiningPreviewBlocks.family(Blocks.PRISMARINE.defaultBlockState()),MiningPreviewBlocks.family(Blocks.WOOL.lightBlue().defaultBlockState()),"mithril materials share a family");
        equal(MiningPreviewBlocks.family(Blocks.CLAY.defaultBlockState()),MiningPreviewBlocks.family(Blocks.INFESTED_COBBLESTONE.defaultBlockState()),"tungsten materials share a family");
        equal(MiningPreviewBlocks.family(Blocks.STAINED_GLASS.red().defaultBlockState()),"","gemstones excluded from Mining Spread");
        equal(MiningPreviewBlocks.family(Blocks.BEDROCK.defaultBlockState()),"","bedrock excluded from Mining Spread");
        equal(MiningPreviewBlocks.family(Blocks.DIAMOND_ORE.defaultBlockState()).equals(MiningPreviewBlocks.family(Blocks.GOLD_ORE.defaultBlockState())),false,"different resources do not connect");
        System.out.println("Mining preview verification: "+checks+" checks passed.");
    }
    private static boolean inside(BlockPos p) {return p.getX()>=-3 && p.getX()<=2 && p.getY()-64>=-3 && p.getY()-64<=2 && p.getZ()>=-3 && p.getZ()<=2;}
}
