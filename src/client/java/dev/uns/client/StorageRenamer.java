package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.mixin.ContainerSlotClickAccessor;
import dev.uns.client.mixin.ScreenWidgetAccessor;
import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;

/** Local display names only. Never changes server item stacks, menu titles or slot commands. */
public final class StorageRenamer {
    private static Editor editor;
    private static boolean consumeRelease;
    private static boolean enabled() {return UnsClient.STATS.flag("storagePreview",false)&&UnsClient.STATS.flag("storageCustomNames",true);}
    private static String namespace() {
        var mc=Minecraft.getInstance();var profile=ProfileAPI.INSTANCE.getProfileUuid();
        return mc.player==null || profile==null || !SkyblockContext.onSkyblock(mc)?"":mc.player.getUUID()+"."+profile;
    }
    private static StorageNameRules.Page scoped(StorageNameRules.Page page) {
        return page!=null&&page.kind()==StorageNameRules.Kind.ENDER_CHEST&&LocationAPI.INSTANCE.getIsland()==SkyBlockIsland.THE_RIFT
            ?new StorageNameRules.Page(StorageNameRules.Kind.RIFT_CHEST,page.number()):page;
    }
    private static String name(StorageNameRules.Page page) {
        String ns=namespace();return !enabled() || page==null || ns.isEmpty()?"":StorageNameRules.alias(UnsClient.STATS.textOption(StorageNameRules.key(ns,page),""));
    }
    static String location(StorageNameRules.Kind kind,int page) {
        var id=new StorageNameRules.Page(kind,page);return StorageNameRules.label(id,name(id));
    }
    static String previewName(StorageNameRules.Page page) {return StorageNameRules.label(scoped(page),name(scoped(page)));}
    static boolean editing(Screen screen) {return editor!=null && editor.screen==screen && editor.valid();}
    private static boolean storageMenu(AbstractContainerScreen<?> screen) {
        return screen.getMenu() instanceof ChestMenu && StorageNameRules.clean(screen.getTitle().getString()).equalsIgnoreCase("Storage");
    }
    private static StorageNameRules.Page hovered(AbstractContainerScreen<?> screen) {
        if(!storageMenu(screen)) return null;
        var slot=((ContainerSlotClickAccessor)screen).uns$hoveredSlot();
        if(slot==null || slot.index<0 || slot.index>=((ChestMenu)screen.getMenu()).getRowCount()*9 || !slot.hasItem()) return null;
        return scoped(StorageNameRules.entry(slot.getItem().getHoverName().getString()));
    }
    public static Component title(AbstractContainerScreen<?> screen,Component original) {
        if(!enabled()) return original;
        var page=scoped(StorageNameRules.title(original.getString()));String custom=name(page);
        if(custom.isBlank()) return original;
        int width=((ContainerSlotClickAccessor)screen).uns$imageWidth()-16;
        String fitted=Minecraft.getInstance().font.plainSubstrByWidth(custom,width);
        return Component.literal(fitted).setStyle(original.getStyle());
    }
    static void init() {
        ItemTooltipCallback.EVENT.register((stack,context,flag,lines)->tooltip(stack,lines));
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(!(screen instanceof AbstractContainerScreen<?> gui) || !(gui.getMenu() instanceof ChestMenu)) return;
            final StorageNameRules.Page[] chosen={scoped(StorageNameRules.title(screen.getTitle().getString()))};
            Button rename=Button.builder(Component.literal("Rename"),b->{
                if(enabled()&&chosen[0]!=null&&!namespace().isEmpty()) editor=new Editor(gui,chosen[0]);
            }).bounds(0,0,54,16).build();
            rename.setTooltip(Tooltip.create(Component.literal("Hover a backpack or Ender Chest page, then click Rename.\nOr press R over the page.")));
            ((ScreenWidgetAccessor)screen).uns$addRenderableWidget(rename);
            ScreenEvents.beforeExtract(screen).register((s,g,x,y,delta)->{
                if(editor!=null&&!editor.valid()) editor=null;
                var hit=hovered(gui);if(hit!=null && !editing(s)) chosen[0]=hit;
                var a=(ContainerSlotClickAccessor)gui;
                rename.setX(a.uns$leftPos()+a.uns$imageWidth()-60);rename.setY(a.uns$topPos()+2);
                rename.visible=enabled()&&storageMenu(gui)&&!editing(s)&&!namespace().isEmpty();
                rename.active=rename.visible&&chosen[0]!=null;
            });
            ScreenEvents.afterExtract(screen).register((s,g,x,y,delta)->{if(editing(s)) editor.draw(g,x,y,delta);});
            ScreenEvents.remove(screen).register(s->{if(editor!=null&&editor.screen==s)editor=null;});
            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,horizontal,vertical)->!editing(s));
            ScreenKeyboardEvents.allowKeyPress(screen).register((s,event)->{
                if(editing(s)) {
                    if(event.key()==InputConstants.KEY_ESCAPE) editor=null;
                    else if(event.key()==InputConstants.KEY_RETURN || event.key()==InputConstants.KEY_NUMPADENTER) editor.save(false);
                    else editor.input.keyPressed(event);
                    return false;
                }
                if(enabled()&&event.key()==InputConstants.KEY_R&&!namespace().isEmpty()) {
                    var page=hovered(gui);if(page==null)page=scoped(StorageNameRules.title(s.getTitle().getString()));
                    if(page!=null) {editor=new Editor(gui,page);editor.skipR=true;return false;}
                }
                return true;
            });
            ScreenKeyboardEvents.allowCharType(screen).register((s,event)->{
                if(!editing(s))return true;
                if(editor.skipR&&(event.codepoint()=='r'||event.codepoint()=='R')) {editor.skipR=false;return false;}
                editor.skipR=false;editor.input.charTyped(event);return false;
            });
        });
    }
    private static void tooltip(ItemStack stack,List<Component> lines) {
        var mc=Minecraft.getInstance();
        if(!enabled() || !(mc.gui.screen() instanceof AbstractContainerScreen<?> gui) || !storageMenu(gui)) return;
        var slot=((ContainerSlotClickAccessor)gui).uns$hoveredSlot();
        var page=hovered(gui);if(page==null || slot.getItem()!=stack || lines.isEmpty()) return;
        String custom=name(page);
        if(!custom.isBlank()) {lines.set(0,Component.literal(custom).setStyle(lines.getFirst().getStyle()));lines.add(1,Component.literal(page.original()).withColor(0xaaaaaa));}
        lines.add(Component.literal("R: Rename storage page").withColor(0xaaaaaa));
    }
    /** Consume modal input before vanilla can click slots or drop the carried item. */
    public static boolean mouseButton(Screen screen,MouseButtonEvent event,int action) {
        if(consumeRelease && event.button()==InputConstants.MOUSE_BUTTON_LEFT && action==InputConstants.RELEASE) {consumeRelease=false;return true;}
        if(!editing(screen)) return false;
        if(action==InputConstants.PRESS&&event.button()==InputConstants.MOUSE_BUTTON_LEFT) {
            consumeRelease=true;editor.click(event);
        }
        return true;
    }
    private static final class Editor {
        final AbstractContainerScreen<?> screen;
        final StorageNameRules.Page page;
        final String accountProfile;
        final EditBox input;
        int x,y,w;boolean skipR;
        Editor(AbstractContainerScreen<?> screen,StorageNameRules.Page page) {
            this.screen=screen;this.page=page;accountProfile=namespace();
            input=new EditBox(Minecraft.getInstance().font,0,0,200,20,Component.literal("Storage name"));
            input.setMaxLength(96);input.setValue(name(page));input.setFocused(true);
            input.setHint(Component.literal("Enter a custom name..."));layout();
        }
        boolean valid() {return enabled() && Minecraft.getInstance().gui.screen()==screen && accountProfile.equals(namespace());}
        void layout() {w=Math.min(284,screen.width-16);x=(screen.width-w)/2;y=Math.max(4,(screen.height-126)/2);input.setX(x+10);input.setY(y+43);input.setWidth(w-20);}
        void save(boolean reset) {
            if(!valid()) {editor=null;return;}
            UnsClient.STATS.setTextOption(StorageNameRules.key(accountProfile,page),reset?"":StorageNameRules.alias(input.getValue()));
            UnsClient.STATS.save();editor=null;
        }
        void click(MouseButtonEvent e) {
            layout();double mx=e.x(),my=e.y();
            if(my>=y+78&&my<y+98) {
                int bw=(w-28)/3;
                if(mx>=x+8&&mx<x+8+bw) {save(false);return;}
                if(mx>=x+14+bw&&mx<x+14+2*bw) {save(true);return;}
                if(mx>=x+20+2*bw&&mx<x+20+3*bw) {editor=null;return;}
            }
            input.mouseClicked(e,false);input.setFocused(true);
        }
        void draw(GuiGraphicsExtractor g,int mx,int my,float delta) {
            layout();HudStyle.use(40);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
            var pose=g.pose();pose.pushMatrix();pose.identity();
            g.fill(0,0,g.guiWidth(),g.guiHeight(),0x99000000);HudStyle.graphicsFrame(g,x,y,w,122);
            var font=Minecraft.getInstance().font;
            HudFont.draw(g,font,HudFont.bold("Rename "+page.original()),x+10,y+9,Ui.ACCENT,false);
            HudFont.draw(g,font,HudFont.text("Saved for this SkyBlock profile"),x+10,y+26,Ui.MUTED,false);
            input.extractRenderState(g,mx,my,delta);
            int bw=(w-28)/3;String[] labels={"Save","Reset","Cancel"};
            for(int i=0;i<3;i++) {
                int bx=x+8+i*(bw+6);boolean hover=mx>=bx&&mx<bx+bw&&my>=y+78&&my<y+98;
                HudStyle.graphicsFrame(g,bx,y+78,bw,20);if(hover)g.fill(bx+2,y+80,bx+bw-2,y+96,0x44666699);
                HudFont.center(g,HudFont.text(labels[i]),bx+bw/2,y+84,Ui.TEXT,false);
            }
            HudFont.draw(g,font,HudFont.text("Blank name restores the original."),x+10,y+108,Ui.MUTED,false);
            pose.popMatrix();
        }
    }
    private StorageRenamer() {}
}
