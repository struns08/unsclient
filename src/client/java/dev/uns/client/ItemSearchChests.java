package dev.uns.client;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Records opened private-island chests by profile and coordinates. */
final class ItemSearchChests {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("Uns");
    private static final Path ROOT=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("uns-chests");
    private static final Map<String,List<Cached>> CHESTS=new LinkedHashMap<>();
    private record Cached(String name,String skyId,String itemId,int amount) {}
    private static UUID loaded;
    private static BlockPos pending;
    private static long pendingAt,openedAt,lastScan;
    private static AbstractContainerScreen<?> open;
    private static String openKey,lastSnapshot="";
    private static UUID openProfile;
    private static BlockPos highlighted;
    private static UUID highlightProfile;

    static void init() {
        tech.thatgravyboat.skyblockapi.api.SkyBlockAPI.getEventBus().register(new ItemSearchChests());
        UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            var client=Minecraft.getInstance();
            if(player!=client.player || !ownIsland() || !UnsClient.STATS.flag("itemSearch",true)) return InteractionResult.PASS;
            var pos=hit.getBlockPos();
            var state=level.getBlockState(pos);
            if(!(state.getBlock() instanceof ChestBlock)) return InteractionResult.PASS;
            var type=state.getValue(ChestBlock.TYPE);
            if(type==ChestType.RIGHT) pos=ChestBlock.getConnectedBlockPos(pos,state);
            pending=pos.immutable();
            pendingAt=System.nanoTime();
            return InteractionResult.PASS;
        });
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof AbstractContainerScreen<?> container) || pending==null || !ownIsland()
                || System.nanoTime()-pendingAt>2_000_000_000L) return;
            int slots=container.getMenu().slots.size()-36;
            if(slots!=27 && slots!=54) return;
            UUID profile=ProfileAPI.INSTANCE.getProfileUuid();
            if(profile==null) return;
            load(profile);
            open=container;openProfile=profile;
            openKey=pending.getX()+","+pending.getY()+","+pending.getZ();
            if(pending.equals(highlighted) && Objects.equals(profile,highlightProfile)) {
                highlighted=null;highlightProfile=null;
            }
            pending=null;
            openedAt=System.nanoTime();lastScan=0;lastSnapshot="";
            ScreenEvents.remove(screen).register(s->{
                if(open==container && System.nanoTime()-openedAt>=800_000_000L) snapshot();
                if(open==container) {open=null;openProfile=null;openKey=null;}
            });
        });
    }
    private static boolean ownIsland() {
        var api=LocationAPI.INSTANCE;
        return api.getIsland()==SkyBlockIsland.PRIVATE_ISLAND && !api.isGuest();
    }
    @tech.thatgravyboat.skyblockapi.api.events.base.Subscription
    private void blockChanged(tech.thatgravyboat.skyblockapi.api.events.level.BlockChangeEvent event) {
        var client=Minecraft.getInstance();
        if(!ownIsland() || client.level==null || event.getState().getBlock() instanceof ChestBlock) return;
        var state=client.level.getBlockState(event.getPos());
        if(!(state.getBlock() instanceof ChestBlock)) return;
        UUID profile=ProfileAPI.INSTANCE.getProfileUuid();
        if(profile==null) return;
        load(profile);
        BlockPos pos=event.getPos();
        if(state.getValue(ChestBlock.TYPE)==ChestType.RIGHT) pos=ChestBlock.getConnectedBlockPos(pos,state);
        String key=pos.getX()+","+pos.getY()+","+pos.getZ();
        if(CHESTS.remove(key)!=null) save();
        if(pos.equals(highlighted) && Objects.equals(profile,highlightProfile)) {highlighted=null;highlightProfile=null;}
    }
    static void tick(Minecraft client) {
        if(open==null) return;
        if(client.gui.screen()!=open || !ownIsland() || !Objects.equals(openProfile,ProfileAPI.INSTANCE.getProfileUuid())) {
            open=null;openProfile=null;openKey=null;return;
        }
        long now=System.nanoTime();
        if(now-openedAt<800_000_000L || now-lastScan<500_000_000L) return;
        lastScan=now;
        snapshot();
    }
    private static void snapshot() {
        if(open==null || openKey==null || !Objects.equals(openProfile,ProfileAPI.INSTANCE.getProfileUuid())) return;
        var menu=open.getMenu();
        List<Cached> items=new ArrayList<>();
        for(int i=0;i<menu.slots.size()-36;i++) {
            var stack=menu.getSlot(i).getItem();
            if(stack.isEmpty()) continue;
            String sky=ItemStackExtensionsKt.getSkyBlockId(stack);
            items.add(new Cached(stack.getHoverName().getString().replaceAll("§.","").strip(),sky==null?"":sky,
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),stack.getCount()));
        }
        String snapshot=new Gson().toJson(items);
        if(!snapshot.equals(lastSnapshot)) {
            lastSnapshot=snapshot;
            CHESTS.put(openKey,List.copyOf(items));
            save();
        }
    }
    static void append(List<ItemSearchData.Entry> out) {
        UUID profile=ProfileAPI.INSTANCE.getProfileUuid();
        if(profile==null) return;
        load(profile);
        for(var chest:CHESTS.entrySet()) for(var cached:chest.getValue()) {
            ItemStack stack=cached.skyId.isBlank()?ItemStack.EMPTY:
                SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(cached.skyId);
            if(stack.isEmpty()) {
                Identifier id=Identifier.tryParse(cached.itemId);
                if(id==null) continue;
                stack=new ItemStack(BuiltInRegistries.ITEM.getValue(id));
            }
            if(!stack.isEmpty()) {
                stack=stack.copy();
                stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal(cached.name));
                out.add(new ItemSearchData.Entry(stack,cached.name,cached.amount,
                    ItemSearchData.Source.CHESTS,"Chest "+chest.getKey(),null));
            }
        }
    }
    static void highlight(String location) {
        try {
            String[] coords=location.substring("Chest ".length()).split(",");
            highlighted=new BlockPos(Integer.parseInt(coords[0]),Integer.parseInt(coords[1]),Integer.parseInt(coords[2]));
            highlightProfile=ProfileAPI.INSTANCE.getProfileUuid();
            var player=Minecraft.getInstance().player;
            if(player!=null) player.sendSystemMessage(ChatMessages.message(ownIsland()
                ?"Chest waypoint set at "+location.substring(6)+"."
                :"Chest waypoint set. Visit your island to see it."));
        } catch(RuntimeException ex) {highlighted=null;highlightProfile=null;}
    }
    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        if(highlighted==null || !ownIsland() || !Objects.equals(highlightProfile,ProfileAPI.INSTANCE.getProfileUuid())
            || !UnsClient.STATS.flag("itemSearch",true)) return;
        CommissionMarkers.drawWaypoint(g,"Saved chest",highlighted.getX(),highlighted.getY(),highlighted.getZ(),Ui.ACCENT);
    }
    private static void load(UUID profile) {
        if(profile.equals(loaded)) return;
        loaded=profile;CHESTS.clear();
        Path file=ROOT.resolve(profile+".json");
        if(!Files.isRegularFile(file)) return;
        try(var reader=Files.newBufferedReader(file)) {
            var json=JsonParser.parseReader(reader).getAsJsonObject();
            for(var e:json.entrySet()) {
                List<Cached> values=new ArrayList<>();
                for(var item:e.getValue().getAsJsonArray()) {
                    var v=item.getAsJsonObject();
                    values.add(new Cached(v.get("name").getAsString(),v.get("skyId").getAsString(),
                        v.get("itemId").getAsString(),v.get("amount").getAsInt()));
                }
                CHESTS.put(e.getKey(),List.copyOf(values));
            }
        } catch(Exception ex) {LOG.warn("Unable to load saved island chest items",ex);}
    }
    private static void save() {
        if(loaded==null) return;
        try {
            Files.createDirectories(ROOT);
            Path target=ROOT.resolve(loaded+".json"),temp=ROOT.resolve(loaded+".tmp");
            try(var writer=Files.newBufferedWriter(temp)) {new Gson().toJson(CHESTS,writer);}
            Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException ex) {LOG.warn("Unable to save island chest items",ex);}
    }
    private ItemSearchChests() {}
}
