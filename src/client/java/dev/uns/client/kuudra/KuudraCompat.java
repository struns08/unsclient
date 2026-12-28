package dev.uns.client.kuudra;

import dev.uns.client.UnsClient;
import dev.uns.client.KuudraTools;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** UNS bindings for the imported NoFrills features. No second event bus or config file. */
public final class KuudraCompat {
    public static final Minecraft mc=Minecraft.getInstance();
    public static final List<Feature> FEATURES=new ArrayList<>();
    public static final List<Setting<?>> SETTINGS=new ArrayList<>();
    public enum APIFlags {UsePricingAPI}
    public static final class Feature {
        public final String name;
        public Feature(String key,APIFlags... unused) {name=key;FEATURES.add(this);}
        public String key() {return "kuudra."+name;}
        public boolean isActive() {return KuudraTools.enabled() && UnsClient.STATS.flag(key(),false);}
        public boolean selected() {return UnsClient.STATS.flag(key(),false);}
        public void set(boolean value) {UnsClient.STATS.setFlag(key(),value);}
    }
    public abstract static class Setting<T> {
        public final String key;
        public final T initial;
        Setting(T value,String name,String prefix) {key=prefix+"."+name;initial=value;SETTINGS.add(this);}
        public abstract T value();
        public abstract void reset();
    }
    public static final class SettingBool extends Setting<Boolean> {
        public SettingBool(boolean v,String n,Feature f) {this(v,n,f.key());}
        public SettingBool(boolean v,String n,String f) {super(v,n,f);}
        public Boolean value() {return UnsClient.STATS.flag(key,initial);}
        public void set(boolean v) {UnsClient.STATS.setFlag(key,v);}
        public void reset() {set(initial);}
    }
    public static final class SettingInt extends Setting<Integer> {
        public SettingInt(int v,String n,Feature f) {super(v,n,f.key());}
        public Integer value() {return UnsClient.STATS.option(key,initial,1_000_001);}
        public void set(int v) {UnsClient.STATS.setOption(key,v);}
        public void reset() {set(initial);}
    }
    public static final class SettingDouble extends Setting<Double> {
        public SettingDouble(double v,String n,Feature f) {super(v,n,f.key());}
        public Double value() {try {double v=Double.parseDouble(UnsClient.STATS.textOption(key,initial.toString()));return Double.isFinite(v)?v:initial;}catch(NumberFormatException e) {return initial;}}
        public void set(double v) {UnsClient.STATS.setTextOption(key,Double.toString(v));}
        public void reset() {set(initial);}
    }
    public static final class SettingString extends Setting<String> {
        public SettingString(String v,String n,String f) {super(v,n,f);}
        public String value() {return UnsClient.STATS.textOption(key,initial);}
        public void set(String v) {UnsClient.STATS.setTextOption(key,v);}
        public void reset() {set(initial);}
    }
    public static final class SettingEnum<E extends Enum<E>> extends Setting<E> {
        public final E[] choices;
        public SettingEnum(E v,Class<E> type,String n,Feature f) {super(v,n,f.key());choices=type.getEnumConstants();}
        public E value() {return choices[UnsClient.STATS.option(key,initial.ordinal(),choices.length)];}
        public void select(int i) {UnsClient.STATS.setOption(key,Math.clamp(i,0,choices.length-1));}
        public void reset() {select(initial.ordinal());}
    }
    public record RenderColor(int argb) {
        public static final RenderColor GREEN=fromHex(0x55ff55),RED=fromHex(0xff5555);
        public RenderColor(int r,int g,int b,int a) {this(a<<24|r<<16|g<<8|b);}
        public static RenderColor fromHex(int hex) {return new RenderColor(0xff000000|hex);}
        public static RenderColor fromHex(int hex,float alpha) {return new RenderColor((Math.round(alpha*255)<<24)|(hex&0xffffff));}
        public static RenderColor fromFormat(net.minecraft.ChatFormatting color) {return fromHex(net.minecraft.network.chat.Style.EMPTY.withColor(color).getColor().getValue());}
        public int hex() {return argb&0xffffff;}
    }
    public static final class SettingColor extends Setting<RenderColor> {
        public SettingColor(RenderColor v,String n,Feature f) {this(v,n,f.key());}
        public SettingColor(RenderColor v,String n,String f) {super(v,n,f);}
        public RenderColor value() {try {return new RenderColor((int)Long.parseLong(UnsClient.STATS.textOption(key,Integer.toUnsignedString(initial.argb(),16)),16));}catch(NumberFormatException e) {return initial;}}
        public void set(int argb) {UnsClient.STATS.setTextOption(key,Integer.toUnsignedString(argb,16));}
        public void reset() {set(initial.argb());}
    }
    public static final class EntityCache {
        private static final List<EntityCache> ALL=new ArrayList<>();
        private final Set<Entity> items=Collections.newSetFromMap(new IdentityHashMap<>());
        public EntityCache() {ALL.add(this);}
        public void add(Entity e) {items.add(e);}
        public List<Entity> get() {items.removeIf(e->e.isRemoved() || e.level()!=mc.level);return List.copyOf(items);}
        public boolean empty() {return get().isEmpty();}
        public Entity getFirst() {var all=get();return all.isEmpty()?null:all.getFirst();}
        public static void clearAll() {ALL.forEach(c->c.items.clear());}
    }
    public record ChatMsgEvent(String msg) {}
    public static final class PartyChatMsgEvent {public final String message;public PartyChatMsgEvent(String s) {message=s;}}
    public static final class EntityNamedEvent {
        public final Entity entity;public final String namePlain;
        public EntityNamedEvent(Entity e,String name) {entity=e;namePlain=name;}
    }
    public static final class WorldTickEvent {}
    public static final class ServerTickEvent {}
    public static final class ServerJoinEvent {}
    public static final class ScreenOpenEvent {}
    public static final class SlotUpdateEvent {
        public final ItemStack stack;public final Slot slot;public final int slotId;public final String title;
        public final boolean isInventory=false;public final AbstractContainerMenu handler;
        public SlotUpdateEvent(Slot s,String t,AbstractContainerMenu h) {slot=s;stack=s.getItem();slotId=s.index;title=t;handler=h;}
        public boolean isPaginatedMenu(String title) {return Utils.isPaginatedMenu(this.title,title);}
    }
    public static final class ScreenRenderEvent {
        public static final class After {
            public final GuiGraphicsExtractor context;public final AbstractContainerMenu handler;
            public After(GuiGraphicsExtractor g,AbstractContainerMenu menu) {context=g;handler=menu;}
        }
    }
    public static final class TooltipRenderEvent {
        public final Slot slot;private final List<Component> lines;
        public TooltipRenderEvent(Slot s,List<Component> lines) {slot=s;this.lines=lines;}
        public void addLine(Component c) {lines.add(c);}
    }
    public static final class WorldRenderEvent {
        public float delta() {return mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);}
        public void drawOutline(AABB box,boolean through,RenderColor color) {var g=Gizmos.cuboid(box,GizmoStyle.stroke(color.argb()));if(through) g.setAlwaysOnTop();}
        public void drawBeam(Vec3 pos,int height,boolean through,RenderColor color) {var g=Gizmos.cuboid(AABB.ofSize(pos,.5,0,.5).expandTowards(0,height,0),GizmoStyle.fill(color.argb()));if(through) g.setAlwaysOnTop();}
    }
    public static final class HudManager {public static void setCustomTitle(String text,int ticks) {mc.gui.hud.setTimes(5,ticks,10);mc.gui.hud.setTitle(Component.literal(text));}}
    public enum Symbols {DUNGEON_STAR;public String toString() {return "✪";}}
    public static final class Config {public static DataFile getDataFile(String name) {return new DataFile(name);}}
    public static final class DataFile {
        private final String name;
        private com.google.gson.JsonObject data=new com.google.gson.JsonObject();
        private String account="";
        DataFile(String name) {this.name=name;}
        public com.google.gson.JsonObject get() {
            String id=mc.player==null?"":mc.player.getUUID().toString();
            if(!id.equals(account)) {
                account=id;
                try {data=com.google.gson.JsonParser.parseString(UnsClient.STATS.textOption("kuudra.cache."+account+"."+name,"{}")).getAsJsonObject();}
                catch(RuntimeException e) {data=new com.google.gson.JsonObject();}
            }
            return data;
        }
        public void save() {UnsClient.STATS.setTextOption("kuudra.cache."+account+"."+name,data.toString());}
    }
    private KuudraCompat() {}
}
