package dev.uns.client.kuudra;

import dev.uns.client.KuudraTools;
import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import static dev.uns.client.kuudra.KuudraCompat.*;

/** Explicit event wiring for the imported handlers; only active Kuudra features scan entities. */
public final class KuudraRuntime {
    private static final Pattern PARTY=Pattern.compile("^Party > (?:\\[[^]]+] )?([A-Za-z0-9_]{1,16}): (.*)$");
    private static final String FRESH="Your Fresh Tools Perk bonus doubles your building speed for the next 10 seconds!";
    private static ClientLevel world;
    private static boolean running;
    private static List<Entity> entities=List.of();
    private static final Map<Integer,String> names=new HashMap<>();
    private static AbstractContainerScreen<?> screen;
    private static List<ItemStack> stacks=List.of();
    private static int freshTicks,lastPing;
    private static boolean pingSeen;
    private static String healthText="";
    private static float previousHealth,dps;
    private static float healthRatio=1;
    private static int dpsTicks;
    private static KuudraUtil.Phase lastPhase=KuudraUtil.Phase.Starting;
    private static int settingsHash;
    private static boolean finished;
    private static int settingsHash() {
        int hash=Objects.hash(KuudraTools.flag("marketPrices",false),KuudraTools.flag("showDps",false));
        for(var feature:KuudraTools.features()) hash=31*hash+Boolean.hashCode(feature.selected());
        for(var setting:SETTINGS) hash=31*hash+Objects.hashCode(setting.value());
        return hash;
    }
    public static List<Entity> entities() {return entities;}
    public static void init() {
        // Force registration once; preserve each upstream feature's disabled default.
        KuudraTools.features();
        ClientTickEvents.END_CLIENT_TICK.register(client->tick());
        ClientReceiveMessageEvents.GAME.register((message,overlay)->{if(!overlay) chat(message.getString());});
        LevelExtractionEvents.END_EXTRACTION.register(context->{
            if(!running || !KuudraTools.enabled() || !KuudraTools.inKuudra() || mc.gui.hud.isHidden()) return;
            var event=new WorldRenderEvent();
            KuudraHitbox.onRender(event);SupplyHighlight.onRender(event);
            DropOffHighlight.onRender(event);BuildPileHighlight.onRender(event);
        });
        ScreenEvents.AFTER_INIT.register((client,s,w,h)->{
            ScreenEvents.afterForeground(s).register((gui,g,x,y,delta)->{
                if(gui==screen && relevant(gui)) KuudraChestValue.onRender(new ScreenRenderEvent.After(g,screen.getMenu()));
            });
            ScreenEvents.remove(s).register(gui->{if(gui==screen) clearScreen();});
        });
        ItemTooltipCallback.EVENT.register((item,context,flag,lines)->{
            if(screen==null || mc.gui.screen()!=screen || !relevant(screen)) return;
            // Resolve the tooltip's own stack, never an unrelated stale hovered inventory slot.
            Slot exact=null;
            for(var slot:screen.getMenu().slots) if(slot.getItem()==item) {exact=slot;break;}
            if(exact==null) for(var slot:screen.getMenu().slots) if(ItemStack.matches(slot.getItem(),item)) {exact=slot;break;}
            if(exact!=null) VesuviusSolver.onTooltip(new TooltipRenderEvent(exact,lines));
        });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("uns","kuudra"),(g,d)->KuudraTools.render(g));
    }
    private static void tick() {
        boolean active=KuudraTools.enabled() && KuudraTools.inKuudra();
        if(world!=mc.level || active!=running) {reset();world=mc.level;running=active;}
        if(!active || mc.player==null) return;
        int selected=settingsHash();
        if(selected!=settingsHash) {settingsHash=selected;names.clear();EntityCache.clearAll();clearScreen();}
        var loaded=new ArrayList<Entity>();mc.level.entitiesForRendering().forEach(loaded::add);entities=List.copyOf(loaded);
        KuudraUtil.onTick(new WorldTickEvent());
        SupplyHighlight.onTick(new WorldTickEvent());
        Set<Integer> ids=new HashSet<>();
        for(var entity:entities) {
            ids.add(entity.getId());var name=entity.getCustomName();
            String text=name==null?"":Utils.toPlain(name);
            if(!Objects.equals(names.put(entity.getId(),text),text)) {
                var event=new EntityNamedEvent(entity,text);
                DropOffHighlight.onNamed(event);BuildPileHighlight.onNamed(event);
            }
        }
        names.keySet().retainAll(ids);
        if(!finished) updateHealth();
    }
    private static void updateHealth() {
        var phase=KuudraUtil.getCurrentPhase();var value=KuudraUtil.getKuudraHealth();
        if(phase!=lastPhase) {dpsTicks=0;dps=0;previousHealth=value.orElse(0f);lastPhase=phase;}
        healthText="";
        if(value.isEmpty()) return;
        float health=value.get();
        healthRatio=health/(phase==KuudraUtil.Phase.Lair?240_000_000f:100_000f);
        if(phase==KuudraUtil.Phase.DPS) healthText=String.format(Locale.US,"Kuudra: %.1f%%",health/1000f);
        if(phase==KuudraUtil.Phase.Lair) {
            if(++dpsTicks>=20) {dps=Math.max(0,previousHealth-health);previousHealth=health;dpsTicks=0;}
            healthText=String.format(Locale.US,"Kuudra: %.1fM",health/1_000_000f);
            if(KuudraTools.flag("showDps",false)) healthText+=String.format(Locale.US,"  (%.1fM DPS)",dps/1_000_000f);
        }
    }
    public static void serverTick(int ping) {
        if(!mc.isSameThread() || !running || pingSeen && lastPing==ping) return;
        pingSeen=true;lastPing=ping;
        if(freshTicks>0) freshTicks--;
        PreMessage.onTick(new ServerTickEvent());
    }
    public static void chat(String raw) {
        if(!KuudraTools.enabled() || !KuudraTools.inKuudra()) return;
        String text=raw.replaceAll("§.","").strip();
        var party=PARTY.matcher(text);
        if(party.matches()) {CratePriority.onPartyMsg(new PartyChatMsgEvent(party.group(2)));return;}
        if(KuudraTools.playerMessage(raw)) return;
        if(text.equals(FRESH)) freshTicks=200;
        FreshTimer.onChatMsg(new ChatMsgEvent(text));
        if(KuudraUtil.isTokensMessage(text)) {finished=true;freshTicks=0;healthText="";}
    }
    public static void reset() {
        EntityCache.clearAll();entities=List.of();names.clear();freshTicks=0;pingSeen=false;
        healthText="";previousHealth=dps=0;dpsTicks=0;lastPhase=KuudraUtil.Phase.Starting;
        finished=false;
        KuudraUtil.onJoin(new ServerJoinEvent());PreMessage.onJoin(new ServerJoinEvent());clearScreen();
    }
    public static String freshText() {return freshTicks>0?String.format(Locale.US,"Fresh Tools: %.1fs",freshTicks/20f):"";}
    public static String healthText() {return healthText;}
    public static int healthColor() {return KuudraRules.healthColor(healthRatio);}
    private static boolean relevant(Screen gui) {
        if(!KuudraTools.enabled() || !(gui instanceof AbstractContainerScreen<?> c) || !(c.getMenu() instanceof ChestMenu)) return false;
        String title=Utils.toPlain(gui.getTitle());
        if(Utils.isPaginatedMenu(title,"Attribute Menu")) return KuudraTools.inSkyblock();
        return KuudraTools.inLootArea() && (title.equals("Perk Menu") || KuudraChestValue.isLootChest(title) || title.startsWith("Kuudra - ") || Utils.isPaginatedMenu(title,"Vesuvius") || Utils.isPaginatedMenu(title,"Croesus"));
    }
    private static void clearScreen() {
        screen=null;stacks=List.of();SlotOptions.clear();KuudraChestValue.onScreen(new ScreenOpenEvent());VesuviusSolver.onScreen(new ScreenOpenEvent());
    }
    public static void update(AbstractContainerScreen<?> gui) {
        if(!relevant(gui)) {if(screen!=null) clearScreen();return;}
        var menu=(ChestMenu)gui.getMenu();int count=menu.getRowCount()*9;
        boolean changed=screen!=gui || stacks.size()!=count;
        if(!changed) for(int i=0;i<count;i++) if(!ItemStack.matches(stacks.get(i),menu.getSlot(i).getItem())) {changed=true;break;}
        if(!changed) return;
        clearScreen();screen=gui;
        var copies=new ArrayList<ItemStack>(count);String title=Utils.toPlain(gui.getTitle());
        for(int i=0;i<count;i++) {
            var slot=menu.getSlot(i);copies.add(slot.getItem().copy());
            var event=new SlotUpdateEvent(slot,title,menu);
            ShardData.onSlotUpdate(event);ShopCleaner.onSlot(event);KuudraChestValue.onSlot(event);VesuviusSolver.onSlotUpdate(event);
        }
        stacks=copies;
    }
    public static boolean block(AbstractContainerScreen<?> gui,Slot slot) {return gui==screen && relevant(gui) && SlotOptions.disabled.contains(slot);}
    public static boolean hide(AbstractContainerScreen<?> gui,Slot slot,GuiGraphicsExtractor g) {
        if(!block(gui,slot)) return false;
        g.item(SlotOptions.BACKGROUND,slot.x,slot.y);return true;
    }
    public static void drawSlot(AbstractContainerScreen<?> gui,Slot slot,GuiGraphicsExtractor g) {
        if(gui!=screen || !relevant(gui)) return;
        var color=SlotOptions.backgrounds.get(slot);
        if(color!=null) g.fill(slot.x,slot.y,slot.x+16,slot.y+16,(color.hex()|0x66000000));
        var count=SlotOptions.counts.get(slot);
        if(count!=null) g.text(mc.font,count,slot.x+17-mc.font.width(count),slot.y+9,0xffffffff,true);
    }
}
