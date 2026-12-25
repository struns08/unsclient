package dev.uns.client;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.ArrayList;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dev.uns.client.mixin.ContainerSlotClickAccessor;
import dev.uns.client.mixin.ScreenWidgetAccessor;

/** Movable inventory overlay. All coordinates, including clicks, use the HUD editor scale. */
public final class SackValueHud {
    private static final int WIDTH=256, VISIBLE=7, ROW=25, TOP=68, SEARCH_Y=47, SEARCH_H=17;
    private static final DashboardTexture PANEL=new DashboardTexture("sack_value");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static String paintKey="";
    private final AbstractContainerScreen<?> screen;
    private final boolean overview;
    private SackValues.View view;
    private HudLayout.Bounds bounds;
    private boolean byItem;
    private int scroll, state=-1;
    private long refreshAt;
    private SearchField input;
    private static SackValueHud active;
    private static boolean consumeRelease;
    private static String pendingSack="";
    private static String query="";
    private static boolean searchFocused;

    static boolean visible() {return active!=null && active.enabled();}
    static void init() {
        ScreenEvents.AFTER_INIT.register((client,screen,width,height)->{
            if(!(screen instanceof AbstractContainerScreen<?> container)) {query="";searchFocused=false;return;}
            String title=SackValues.clean(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
            boolean overview=title.equals("sack of sacks");
            if(!overview && !title.endsWith(" sack")) {query="";searchFocused=false;return;}
            var panel=new SackValueHud(container,overview);
            ScreenEvents.afterForeground(screen).register(panel::render);
            ScreenEvents.remove(screen).register(s->{if(active==panel) active=null;searchFocused=false;});
            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,h,v)->panel.scroll(x,y,v));
        });
    }

    /** Called on the client thread before the container processes mouse input. */
    public static boolean mouseButton(Screen screen,MouseButtonEvent event,int action) {
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT) return false;
        if(action==0 && consumeRelease) {
            consumeRelease=false;
            return true;
        }
        if(action==1) consumeRelease=false;
        if(action!=1 || active==null || active.screen!=screen) return false;
        boolean handled=!active.click(screen,event);
        if(handled) consumeRelease=true;
        return handled;
    }

    private SackValueHud(AbstractContainerScreen<?> screen,boolean overview) {
        this.screen=screen;
        this.overview=overview;
        var initial=bounds(screen.width,screen.height,0);
        input=new SearchField(screen,Minecraft.getInstance().font,initial.x(),initial.y(),1,1,Component.literal("Search sacks"));
        input.setMaxLength(80);
        input.setResponder(this::setQuery);
        ((ScreenWidgetAccessor)screen).uns$addRenderableWidget(input);
    }

    private static final class SearchField extends EditBox {
        private final Screen parent;
        SearchField(Screen parent,net.minecraft.client.gui.Font font,int x,int y,int width,int height,Component label) {
            super(font,x,y,width,height,label);
            this.parent=parent;
            setBordered(false);
            setTextColor(0);
            setTextShadow(false);
        }
        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta) {}
        @Override public boolean keyPressed(KeyEvent event) {
            if(isFocused()&&event.key()==InputConstants.KEY_ESCAPE) {setFocused(false);parent.setFocused(null);return true;}
            return super.keyPressed(event)||isFocused();
        }
    }

    private boolean enabled() {
        return UnsClient.STATS.flag("sackValue",true) && SkyblockContext.onSkyblock(Minecraft.getInstance());
    }

    private List<SackValues.Row> rows() {
        List<SackValues.Row> rows=overview && !byItem?view.sacks():view.items();
        String term=query.strip().toLowerCase(Locale.ROOT);
        if(term.isEmpty()) return rows;
        List<SackValues.Row> filtered=new ArrayList<>();
        for(var row:rows) {
            boolean match=overview && !byItem
                ?SackValues.sackMatches(row.icon(),term) || row.name().toLowerCase(Locale.ROOT).contains(term)
                :row.name().toLowerCase(Locale.ROOT).contains(term) || SackValues.itemMatches(row.icon(),term);
            if(match) filtered.add(row);
        }
        return filtered;
    }

    private void setQuery(String value) {
        query=value.length()>80?value.substring(0,80):value;
        scroll=0;
    }

    public static void drawSlot(GuiGraphicsExtractor g,AbstractContainerScreen<?> screen,Slot slot) {
        if(active==null || active.screen!=screen || !active.enabled() || query.isBlank()
                || slot.container instanceof Inventory || !slot.hasItem()) return;
        boolean match=active.overview?SackValues.sackMatches(slot.getItem(),query)
            :SackValues.sackItem(slot.getItem()) && SackValues.itemMatches(slot.getItem(),query);
        if(match) {
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0x8844ff66);
            g.fill(slot.x,slot.y,slot.x+16,slot.y+1,0xff60ff83);
            g.fill(slot.x,slot.y+15,slot.x+16,slot.y+16,0xff60ff83);
        }
    }

    private boolean scroll(double x,double y,double dy) {
        if(bounds==null || !enabled() || !bounds.contains(x,y) || rows().size()<=VISIBLE) return true;
        scroll=Math.clamp(scroll-(int)Math.signum(dy),0,rows().size()-VISIBLE);
        return false;
    }

    private boolean click(Screen current,MouseButtonEvent e) {
        if(e.button()!=InputConstants.MOUSE_BUTTON_LEFT || bounds==null || !enabled()) return true;
        if(!bounds.contains(e.x(),e.y())) {searchFocused=false;input.setFocused(false);current.setFocused(null);return true;}
        double x=(e.x()-bounds.x())*WIDTH/bounds.width();
        double y=(e.y()-bounds.y())*height(rows().size())/bounds.height();
        if(y>=SEARCH_Y && y<SEARCH_Y+SEARCH_H) {
            if(x>=WIDTH-23) input.setValue("");
            searchFocused=true;
            input.setFocused(true);
            current.setFocused(input);
            input.mouseClicked(e,false);
            return false;
        }
        searchFocused=false;input.setFocused(false);current.setFocused(null);
        if(!overview) return false;
        if(y>=0 && y<25 && x>=WIDTH-108 && x<WIDTH) {
            byItem=x>=WIDTH-54;
            scroll=0;
            refreshAt=0;
            return false;
        }
        int index=scroll+(int)((y-TOP)/ROW);
        if(y<TOP || y>=TOP+VISIBLE*ROW || index>=rows().size()) return false;
        var target=rows().get(index).target();
        if(target==null) return false;
        open(current,target);
        return false;
    }

    private void open(Screen current,SackValues.Target target) {
        var client=Minecraft.getInstance();
        var menu=screen.getMenu();
        if(current!=screen || client.gui.screen()!=screen || client.player==null || client.gameMode==null
            || client.player.containerMenu!=menu || !menu.getCarried().isEmpty()) return;
        int slot=target.slot();
        if(slot<0 || slot>=menu.slots.size()-36 || !target.id().equals(SackValues.id(menu.getSlot(slot).getItem()))) {
            refreshAt=0;
            return;
        }
        var actual=menu.getSlot(slot);
        ((ContainerSlotClickAccessor)screen).uns$slotClicked(actual,actual.index,1,ContainerInput.PICKUP);
        refreshAt=0;
    }

    private void render(Screen current,GuiGraphicsExtractor g,int mx,int my,float delta) {
        if(!enabled()) return;
        active=this;
        long now=System.nanoTime();
        int nextState=screen.getMenu().getStateId();
        if(view==null || state!=nextState || now>=refreshAt) {
            view=SackValues.read(screen,overview);
            state=nextState;
            refreshAt=now+400_000_000L;
        }
        if(overview&&!pendingSack.isBlank()) {
            for(var row:view.sacks()) if(row.target()!=null&&SackValues.sameSack(row.target().id(),pendingSack)) {
                SackValues.Target target=row.target();pendingSack="";open(current,target);break;
            }
        }
        var rows=rows();
        scroll=Math.clamp(scroll,0,Math.max(0,rows.size()-VISIBLE));
        bounds=bounds(screen.width,screen.height,rows.size());
        updateInputBounds(rows.size());
        searchFocused=input.isFocused();
        int localY=bounds.contains(mx,my)?(my-bounds.y())*height(rows.size())/bounds.height():-1;
        draw(g,bounds,rows,view.total(),overview,byItem,scroll,localY,query,searchFocused);
    }

    private void updateInputBounds(int count) {
        int h=height(count);
        input.setX(bounds.x()+Math.round(bounds.width()*8f/WIDTH));
        input.setY(bounds.y()+Math.round(bounds.height()*SEARCH_Y/(float)h));
        input.setWidth(Math.max(1,Math.round(bounds.width()*(WIDTH-16f)/WIDTH)));
        input.setHeight(Math.max(1,Math.round(bounds.height()*SEARCH_H/(float)h)));
    }

    private static int height(int count) {
        return count==0?89:TOP+Math.min(VISIBLE,count)*ROW+6;
    }
    static int fullHeight() { return height(VISIBLE); }
    static void openSack(String id) { pendingSack=id==null?"":id; }
    private static HudLayout.Bounds bounds(int w,int h,int count) {
        // Anchor to the full editor rectangle so shorter lists don't move the header.
        var full=HudLayout.bounds(9,w,h,WIDTH,fullHeight());
        int actualHeight=Math.max(1,Math.round(full.height()*height(count)/(float)fullHeight()));
        return new HudLayout.Bounds(full.x(),full.y(),full.width(),actualHeight);
    }
    static HudLayout.Bounds previewBounds(int w,int h) { return bounds(w,h,VISIBLE); }

    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,List<SackValues.Row> rows,
                             long total,boolean overview,boolean byItem,int offset,int mouseY,String search,boolean focused) {
        HudStyle.use(33);
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int h=height(rows.size()),accent=Ui.ACCENT;
        String key=h+"/"+accent+"/"+overview+"/"+byItem+"|"+HudStyle.design();
        if(!key.equals(paintKey)) {
            PANEL.resize(WIDTH*3,h*3);
            CANVAS.begin(PANEL.pixels(),WIDTH*3,h*3,3);
            HudStyle.panel(CANVAS,WIDTH,h,accent,"cube");
            if(overview) {
                CANVAS.round(WIDTH-102,5,96,16,5,0x77050810);
                CANVAS.round(WIDTH-(byItem?54:102),5,48,16,5,Ui.alpha(accent,.21f));
            }
            CANVAS.round(8,SEARCH_Y,WIDTH-16,SEARCH_H,4,0xaa050810);
            for(int i=1;i<Math.min(VISIBLE,rows.size());i++)
                CANVAS.fill(9,TOP+i*ROW,WIDTH-18,.65f,0x22e2e6ff);
            CANVAS.end();
            PANEL.upload();
            paintKey=key;
        }
        PANEL.draw(g,b.x(),b.y(),b.width(),b.height());
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(b.x(),b.y());
        pose.scale(b.width()/(float)WIDTH,b.height()/(float)h);
        var font=Minecraft.getInstance().font;
        HudFont.draw(g,font,HudFont.bold("SACK VALUE"),HudStyle.TITLE_X,9,accent,false);
        if(overview) {
            HudFont.center(g,HudFont.bold("Sacks"),WIDTH-78,9,byItem?HudStyle.MUTED:accent,false);
            HudFont.center(g,HudFont.bold("Items"),WIDTH-30,9,byItem?accent:HudStyle.MUTED,false);
        }
        String source=UnsClient.STATS.flag("sackValueBazaar",false)?"Bazaar":"NPC sell";
        var sum=HudFont.bold(total<0?"—":money(total));
        int sumX=WIDTH-12-font.width(sum);
        HudFont.draw(g,font,HudFont.fit(overview?"Known total · "+source:source+" total",sumX-18),10,32,HudStyle.LABEL,false);
        HudFont.draw(g,font,sum,sumX,32,HudStyle.GOLD,false);
        g.fill(9,44,WIDTH-9,45,0x25edf1ff);
        int fieldColor=focused?accent:HudStyle.MUTED;
        String searchText=search.isEmpty()?(focused?"":"Search items..."):search;
        if(focused && (System.currentTimeMillis()/530)%2==0) searchText+="|";
        HudFont.draw(g,font,HudFont.fit(searchText,WIDTH-42),13,SEARCH_Y+5,fieldColor,false);
        if(!search.isEmpty()) HudFont.draw(g,font,HudFont.bold("×"),WIDTH-20,SEARCH_Y+5,accent,false);
        if(rows.isEmpty()) {
            String empty=!search.isBlank()?"No matching valued entries.":overview?(byItem?"Open a sack to sync its items.":"No sacks found."):"No valued items.";
            HudFont.draw(g,font,HudFont.fit(empty,WIDTH-20),10,TOP+4,HudStyle.MUTED,false);
        }
        for(int i=0;i<VISIBLE && i+offset<rows.size();i++) {
            var row=rows.get(i+offset);
            int y=TOP+i*ROW;
            boolean clickable=overview && row.target()!=null;
            boolean hover=clickable && mouseY>=y && mouseY<y+ROW;
            if(!search.isBlank()) g.fill(5,y,WIDTH-7,y+ROW,0x2535e96a);
            if(hover) g.fill(5,y,WIDTH-7,y+ROW,Ui.alpha(accent,.13f));
            g.item(row.icon(),10,y+4);
            var price=HudFont.text(row.value()<0?"—":money(row.value()));
            int priceX=WIDTH-(clickable?22:12)-font.width(price);
            int lineY=row.detail().isEmpty()?y+8:y+3;
            var amount=HudFont.text(row.count()>0?" ×"+compactCount(row.count()):"");
            var label=HudFont.fit(row.name(),priceX-40-font.width(amount));
            HudFont.draw(g,font,label,32,lineY,hover?0xffffffff:HudStyle.LABEL,false);
            HudFont.draw(g,font,amount,32+font.width(label),lineY,HudStyle.MUTED,false);
            if(!row.detail().isEmpty()) HudFont.draw(g,font,HudFont.fit(row.detail(),priceX-40),32,y+14,HudStyle.MUTED,false);
            HudFont.draw(g,font,price,priceX,y+8,HudStyle.GOLD,false);
            if(clickable) HudFont.draw(g,font,HudFont.bold(">"),WIDTH-16,y+8,hover?0xffffffff:accent,false);
        }
        if(rows.size()>VISIBLE) {
            int track=VISIBLE*ROW,thumb=Math.max(10,track*VISIBLE/rows.size());
            int top=TOP+(track-thumb)*offset/(rows.size()-VISIBLE);
            g.fill(WIDTH-5,TOP,WIDTH-3,TOP+track,0x3affffff);
            g.fill(WIDTH-5,top,WIDTH-3,top+thumb,accent);
        }
        pose.popMatrix();
    }

    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {
        List<SackValues.Row> samples=List.of(
            sample("Mining Sack","Enchanted Diamond",Items.DIAMOND,384000),
            sample("Foraging Sack","Deep Root",Items.OAK_LOG,225400),
            sample("Fishing Sack","Lily Pad",Items.LILY_PAD,96000),
            sample("Combat Sack","Ender Pearl",Items.ENDER_PEARL,52400),
            sample("Agronomy Sack","Wheat",Items.WHEAT,42300),
            sample("Husbandry Sack","Leather",Items.LEATHER,18100),
            sample("Flower Sack","Poppy",Items.POPPY,6300));
        draw(g,b,samples,samples.stream().mapToLong(SackValues.Row::value).sum(),true,false,0,-1,"",false);
    }

    private static SackValues.Row sample(String name,String detail,net.minecraft.world.item.Item item,long value) {
        return new SackValues.Row(name,detail,0,value,new ItemStack(item),new SackValues.Target(-1,"",name));
    }

    private static String money(long value) {
        if (UnsClient.STATS.flag("sackValueShortPrices", false)) {
            if (value >= 1_000_000) return String.format(Locale.US, "%.1fm", value / 1_000_000d);
            if (value >= 1_000) return String.format(Locale.US, "%.1fk", value / 1_000d);
        }
        return NumberFormat.getIntegerInstance(Locale.US).format(value);
    }

    private static String compactCount(int value) {
        if (value >= 1_000_000) return String.format(Locale.US, "%.1fm", value / 1_000_000d);
        if (value >= 10_000) return String.format(Locale.US, "%.0fk", value / 1_000d);
        if (value >= 1_000) return String.format(Locale.US, "%.1fk", value / 1_000d);
        return Integer.toString(value);
    }

}
