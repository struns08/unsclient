package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

public final class UnsClient implements ClientModInitializer {
    public static KeyMapping openKey, autoClickKey, freelookKey;
    public static final Stats STATS = new Stats();
    private static boolean openRequested;
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Uns");

    @Override public void onInitializeClient() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("uns", "general"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.open_gui", InputConstants.UNKNOWN.getValue(), category));
        autoClickKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.auto_click", InputConstants.UNKNOWN.getValue(), category));
        freelookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.uns.freelook", InputConstants.UNKNOWN.getValue(), category));
        STATS.load();
        STATS.starts++;
        STATS.save();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var root=ClientCommands.literal("uns").executes(context -> {
                // Chat closes itself after dispatching a command. Open on the next tick.
                openRequested = true;
                LOGGER.info("/uns requested");
                return 1;
            });
            var slayers=ClientCommands.literal("slayers");
            for(String name:new String[]{"revenant","tarantula","sven","voidgloom","demonlord","vampire"})
                slayers.then(ClientCommands.literal(name).executes(context->Slayers.sendBest(name)));
            dispatcher.register(root.then(slayers));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openRequested) {
                openRequested = false;
                open();
            }
            while (openKey.consumeClick()) if (client.gui.screen() == null) openRequested=true;
            STATS.tick(client);
            VisualFeatures.tick(client);
            Slayers.tick(client);
            EntityGlow.tick(client);
            CommissionMarkers.tick(client);
            MiningFeatures.tick(client);
            CrystalSharing.tick(client);
            AutoClicker.tick(client);
            Freelook.tick();
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register(
            (message,overlay) -> {
                if(overlay) VisualFeatures.actionBar(message.getString());
                else {MiningFeatures.chat(message.getString());AbilityReady.chat(message.getString());Slayers.chat(message.getString());DropAlerts.chat(message,false);}
            });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register(Slayers::allowChat);
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.MODIFY_GAME.register(VisualFeatures::filterActionBar);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.ARMOR_BAR,
            original -> (g,d) -> { if(!VisualFeatures.bars()) original.extractRenderState(g,d); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HEALTH_BAR,
            original -> (g,d) -> { if(!VisualFeatures.bars()) original.extractRenderState(g,d); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.FOOD_BAR,
            original -> (g,d) -> { if(!VisualFeatures.bars()) original.extractRenderState(g,d); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
            Identifier.fromNamespaceAndPath("uns","status_bars"),VisualFeatures::renderBars);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","commission_markers"),CommissionMarkers::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","mining_features"),MiningFeatures::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","ability_ready"),AbilityReady::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","slayers"),Slayers::render);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("uns","drop_alerts"),DropAlerts::render);
        Runtime.getRuntime().addShutdownHook(new Thread(STATS::save, "Uns settings save"));
    }

    public static void open() {
        var client = Minecraft.getInstance();
        client.gui.setScreen(new UnsScreen());
        LOGGER.info("Uns GUI opened");
    }

    public static final class Stats {
        private final Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("uns.properties");
        private final Properties data = new Properties();
        public long starts, seconds;
        public boolean trackPlaytime = true, trackLocations = true;
        public boolean commissionMarkers;
        public boolean autoClickEnabled() { return Boolean.parseBoolean(data.getProperty("autoClickEnabled","false")); }
        public boolean flag(String key,boolean fallback) { return Boolean.parseBoolean(data.getProperty("visual."+key,""+fallback)); }
        public void setFlag(String key,boolean value) { data.setProperty("visual."+key,""+value); }
        public int option(String key,int fallback,int count) {
            try { return Math.floorMod(Integer.parseInt(data.getProperty("visual."+key,""+fallback)),count); }
            catch(NumberFormatException ex) { return fallback; }
        }
        public void setOption(String key,int value) { data.setProperty("visual."+key,""+value); }
        public String textOption(String key,String fallback) { return data.getProperty("text."+key,fallback); }
        public void setTextOption(String key,String value) { data.setProperty("text."+key,value); }
        public void toggleAutoClick() { data.setProperty("autoClickEnabled",""+!autoClickEnabled()); }
        public boolean emissariesOnlyDone() { return Boolean.parseBoolean(data.getProperty("emissariesOnlyDone","false")); }
        public void setEmissariesOnlyDone(boolean value) { data.setProperty("emissariesOnlyDone",""+value); }
        public boolean crystalSharing() { return true; }
        public int clickRate() {
            try { return Math.max(1,Math.min(10,Integer.parseInt(data.getProperty("clickRate","10")))); }
            catch(NumberFormatException ex) { return 10; }
        }
        public void setClickRate(int cps) { data.setProperty("clickRate",""+Math.max(1,Math.min(10,cps))); }
        public static final String[] EXTRA={"emissaries","fetchur","puzzler","commissionHud","powderHud","hollowsMap"};
        public boolean extra(int index) { return Boolean.parseBoolean(data.getProperty(EXTRA[index],"false")); }
        public void toggleExtra(int index) { data.setProperty(EXTRA[index],Boolean.toString(!extra(index))); }
        public int hudAnchor(int index) {
            try { return Math.floorMod(Integer.parseInt(data.getProperty("hudAnchor."+index,""+index)),4); }
            catch(NumberFormatException ex) { return index%4; }
        }
        public void cycleHudAnchor(int index) { data.setProperty("hudAnchor."+index,""+((hudAnchor(index)+1)%4)); }
        public float hudPosition(int index,boolean horizontal) {
            try { return Math.max(0,Math.min(1,Float.parseFloat(data.getProperty("hudPos."+index+(horizontal?".x":".y"),"-1")))); }
            catch(NumberFormatException ex) { return -1; }
        }
        public boolean hasHudPosition(int index) { return data.containsKey("hudPos."+index+".x") && data.containsKey("hudPos."+index+".y"); }
        public void setHudPosition(int index,float x,float y) {
            data.setProperty("hudPos."+index+".x",""+Math.max(0,Math.min(1,x)));
            data.setProperty("hudPos."+index+".y",""+Math.max(0,Math.min(1,y)));
        }
        public float hudScale(int index) {
            try { return Math.max(.5f,Math.min(2f,Float.parseFloat(data.getProperty("hudScale."+index,"1")))); }
            catch(NumberFormatException ex) { return 1; }
        }
        public void setHudScale(int index,float scale) { data.setProperty("hudScale."+index,""+Math.max(.5f,Math.min(2f,scale))); }
        public void resetHudPositions() {
            for(int i=0;i<5;i++) {data.remove("hudPos."+i+".x");data.remove("hudPos."+i+".y");data.remove("hudAnchor."+i);data.remove("hudScale."+i);}
        }
        private long lastTick = System.nanoTime(), pending;
        private int dirtySeconds;
        private boolean inWorld;

        private long number(String key) {
            try { return Math.max(0, Long.parseLong(data.getProperty(key, "0"))); }
            catch (NumberFormatException ex) { return 0; }
        }
        public void load() {
            if (Files.exists(file)) try (var in = Files.newInputStream(file)) { data.load(in); }
            catch (IOException ignored) { }
            starts = number("starts"); seconds = number("seconds");
            trackPlaytime = Boolean.parseBoolean(data.getProperty("trackPlaytime", "true"));
            trackLocations = Boolean.parseBoolean(data.getProperty("trackLocations", "true"));
            commissionMarkers = Boolean.parseBoolean(data.getProperty("commissionMarkers", "false"));
        }
        public synchronized void save() {
            data.setProperty("starts", Long.toString(starts));
            data.setProperty("seconds", Long.toString(seconds));
            data.setProperty("trackPlaytime", Boolean.toString(trackPlaytime));
            data.setProperty("trackLocations", Boolean.toString(trackLocations));
            data.setProperty("commissionMarkers", Boolean.toString(commissionMarkers));
            try {
                Files.createDirectories(file.getParent());
                Path temp=file.resolveSibling(file.getFileName()+".tmp");
                try (var out = Files.newOutputStream(temp)) { data.store(out, "Uns local statistics"); }
                try { Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
                catch (AtomicMoveNotSupportedException ex) { Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING); }
            } catch (IOException ex) { LOGGER.warn("Could not save Uns statistics",ex); }
        }
        public long daily(LocalDate date) { return number("day." + date); }
        public Map<String, Long> locations() {
            Map<String, Long> result = new LinkedHashMap<>();
            for (String key : data.stringPropertyNames()) if (key.startsWith("place.") && !key.equals("place.Unknown location"))
                result.put(key.substring(6), number(key));
            return result;
        }
        public void tick(Minecraft client) {
            long now = System.nanoTime();
            long elapsed = Math.min(now - lastTick, 5_000_000_000L);
            lastTick = now;
            boolean playing=client.level!=null && client.player!=null;
            if (!playing || (!trackPlaytime && !trackLocations)) {
                if(inWorld && dirtySeconds>0) { save(); dirtySeconds=0; }
                inWorld=playing; pending=0; return;
            }
            if(!inWorld) { inWorld=true; pending=0; return; }
            pending += elapsed;
            while(pending>=1_000_000_000L) {
                pending-=1_000_000_000L;
                if (trackPlaytime) {
                    seconds++;
                    String day = "day." + LocalDate.now();
                    data.setProperty(day, Long.toString(number(day) + 1));
                }
                if (trackLocations) {
                    String place=SkyblockContext.area(client);
                    if(!place.isEmpty()) {
                        String key="place."+place;
                        data.setProperty(key,Long.toString(number(key)+1));
                    }
                }
                if (++dirtySeconds >= 10) { dirtySeconds = 0; save(); }
            }
        }
    }
}
