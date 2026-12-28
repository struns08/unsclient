package dev.uns.client;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Mines of Divan helper: Skyblocker search, SkyOcean reset/height guidance and
 * SkyHanni loot cooldown/rendering behavior, adapted to UNS events and UI.
 */
public final class MetalDetectorSolver {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(task->{var thread=new Thread(task,"UNS Metal Detector");thread.setDaemon(true);return thread;});
    private static final long FRESH=2_000_000_000L;
    private static final MetalDetectorReadings readings=new MetalDetectorReadings();
    private static Object world;
    private static BlockPos center;
    private static MetalDetectorSearch search=new MetalDetectorSearch();
    private static MetalDetectorSearch.Result result=MetalDetectorSearch.Result.empty();
    private static CompletableFuture<MetalDetectorSearch.Result> calculation;
    private static long lastKeeperScan,lastMines;
    private static BlockPos announced;
    private static int lastCount=-1;
    private static boolean wasActive;

    static void init(){
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player,level,hand)->{
            var client=Minecraft.getInstance();
            if(player==client.player&&hand==InteractionHand.MAIN_HAND&&player.isShiftKeyDown()&&holding(client)
                &&active(client)&&UnsClient.STATS.flag("metalDetectorSneakReset",true))reset();
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->clearWorld());
    }
    private static boolean active(Minecraft client){
        if(!UnsClient.STATS.flag("metalDetectorSolver",false)||client.player==null||client.level==null||!SkyblockContext.onSkyblock(client))return false;
        String area=SkyblockContext.area(client);long now=System.nanoTime();
        if(area.equalsIgnoreCase("Mines of Divan")){lastMines=now;return true;}
        return area.isBlank()&&now-lastMines<FRESH;
    }
    private static boolean holding(Minecraft client){
        if(client.player==null)return false;
        var stack=client.player.getMainHandItem();
        if("DWARVEN_METAL_DETECTOR".equals(ItemStackExtensionsKt.getSkyBlockId(stack)))return true;
        var data=stack.get(DataComponents.CUSTOM_DATA);
        return data!=null&&"DWARVEN_METAL_DETECTOR".equals(data.copyTag().getStringOr("id",""));
    }
    static void reset(){clearSearch();readings.clear(System.nanoTime(),500_000_000L);}
    private static void clearSearch(){
        if(calculation!=null)calculation.cancel(true);calculation=null;
        search=new MetalDetectorSearch();result=MetalDetectorSearch.Result.empty();
        readings.clear(0,0);announced=null;lastCount=-1;
    }
    private static void clearWorld(){clearSearch();world=null;center=null;lastKeeperScan=lastMines=0;wasActive=false;}
    private static void syncWorld(Minecraft client){if(world!=client.level){clearWorld();world=client.level;}}
    private static void findCenter(Minecraft client,long now){
        if(center!=null||now-lastKeeperScan<1_000_000_000L)return;
        lastKeeperScan=now;
        for(var keeper:client.level.getEntitiesOfClass(ArmorStand.class,client.player.getBoundingBox().inflate(500),ArmorStand::hasCustomName)){
            BlockPos found=MetalDetectorSearch.keeperCenter(keeper.getName().getString(),keeper.blockPosition());
            if(found!=null){center=found;readings.retry();return;}
        }
    }
    static void tick(Minecraft client){
        syncWorld(client);
        if(!active(client)){
            if(wasActive){clearSearch();center=null;lastKeeperScan=0;}wasActive=false;return;
        }
        wasActive=true;long now=System.nanoTime();findCenter(client,now);
        if(calculation!=null&&calculation.isDone()){
            try{apply(client,calculation.join());}catch(CancellationException ignored){}catch(CompletionException error){
                org.slf4j.LoggerFactory.getLogger("Uns").warn("Metal detector search failed; restarting",error);clearSearch();
            }finally{calculation=null;}
        }
        if(calculation!=null)return;
        var sample=readings.take(client.player.position(),now,result.candidates().isEmpty());if(sample==null)return;
        Vec3 position=sample.position();var engine=search;BlockPos knownCenter=center;double reading=sample.distance();
        int minY=client.level.getMinY()+1,maxY=Math.min(client.level.getMaxY(),(int)Math.floor(position.y));
        calculation=CompletableFuture.supplyAsync(()->engine.accept(position,reading,knownCenter,minY,maxY),WORKER);
    }
    private static void apply(Minecraft client,MetalDetectorSearch.Result next){
        result=next;int count=next.candidates().size();
        if(count==1){
            BlockPos chest=next.candidates().getFirst().below();
            if(!chest.equals(announced)){
                announced=chest;
                client.player.sendSystemMessage(ChatMessages.message("Treasure found at "+chest.getX()+", "+chest.getY()+", "+chest.getZ()+"."));
                if(UnsClient.STATS.flag("metalDetectorSound",false))client.player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value(),1,1);
            }
        }else{
            announced=null;
            if(count!=lastCount&&UnsClient.STATS.flag("metalDetectorChatProgress",false))
                client.player.sendSystemMessage(ChatMessages.message(count==0?"Stand still with the detector to refresh its reading.":count+" possible treasure locations. Move, then stand still to narrow them down."));
        }
        lastCount=count;
    }
    public static void actionBar(String raw){
        var client=Minecraft.getInstance();syncWorld(client);
        if(!active(client))return;
        double value=MetalDetectorSearch.parseDistance(raw);if(value<0)return;
        readings.observe(client.player.position(),value,System.nanoTime());
    }
    public static void chat(String raw){if(active(Minecraft.getInstance())&&!ActualGameChat.isPlayerMessage(raw)&&MetalDetectorSearch.isLoot(raw))reset();}
    static void render(GuiGraphicsExtractor g,DeltaTracker delta){
        var client=Minecraft.getInstance();
        if(!active(client)||client.gui.screen()!=null||world!=client.level)return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));HudStyle.use(36);
        int accent=VisualFeatures.color(UnsClient.STATS.option("metalDetectorColor",7,VisualFeatures.PALETTE.length));
        var candidates=result.candidates();int count=candidates.size();
        int limit=new int[]{1,3,5,8}[UnsClient.STATS.option("metalDetectorCandidateLimit",3,4)];
        if(count==1||count>1&&count<=limit&&UnsClient.STATS.flag("metalDetectorPossibles",true)){
            var chests=candidates.stream().map(BlockPos::below).toList();
            MetalDetectorOverlay.markers(g,chests,accent,count==1);
        }
        if(UnsClient.STATS.flag("metalDetectorHud",true)&&(holding(client)||readings.distance()>=0||count>0))
            MetalDetectorOverlay.status(g,MetalDetectorOverlay.bounds(g.guiWidth(),g.guiHeight()),status(client),detail(client),accent,count==1);
    }
    private static String status(Minecraft client){
        int count=result.candidates().size();
        if(count==1)return "Treasure located!";
        if(calculation!=null)return "Checking detector reading...";
        if(count>0)return count+" possible locations";
        if(readings.distance()<0)return "Waiting for detector reading";
        return "Stand still to take a reading";
    }
    private static String detail(Minecraft client){
        if(result.candidates().size()==1){
            BlockPos chest=result.candidates().getFirst().below();
            String range=Math.round(client.player.position().distanceTo(Vec3.atCenterOf(chest)))+"m away";
            return UnsClient.STATS.flag("metalDetectorCoordinates",false)?range+"  "+chest.getX()+", "+chest.getY()+", "+chest.getZ():range+(UnsClient.STATS.flag("metalDetectorTracers",true)?" - follow the tracer":" - chest marked");
        }
        if(!holding(client))return "Hold your Metal Detector to continue";
        if(center!=null&&client.player.getY()>center.getY()-2)return "Move down to the treasure floor";
        if(System.nanoTime()-readings.lastUpdate()>FRESH)return "Hold the detector; waiting for fresh data";
        return result.candidates().isEmpty()?(center==null?"Searching without a Keeper is supported":"Waiting for a stable detector reading"):"Move to another spot, then stand still";
    }
    private MetalDetectorSolver(){}
}
