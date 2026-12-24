package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Inventory-side recipe checklist, using current inventory and synced sack counts. */
public final class CraftHelper {
    private static final int WIDTH=220,TOP=58,ROW=31,LIMIT=8;
    private record Need(String id,ItemStack stack,long required,int depth,String path) {
        Need(String id,ItemStack stack,long required) {this(id,stack,required,0,id);}
    }
    private static final Set<String> expanded=new HashSet<>();
    private static List<Need> roots=List.of();
    private static int scroll;
    private static String cacheKey="";
    private static List<Need> needs=List.of();
    private static long refreshedAt;
    private static final Map<String,Long> owned=new HashMap<>();
    private static net.minecraft.client.gui.screens.Screen drawnScreen;
    private static HudLayout.Bounds drawnBounds;
    private static int drawnHeight;
    private static final org.joml.Matrix3x2f screenToPanel=new org.joml.Matrix3x2f();
    private static List<Control> controls=List.of();
    private static final class Control extends net.minecraft.client.gui.components.AbstractWidget {
        private final Runnable action;
        Control(Runnable action) {super(0,0,1,1,Component.literal("Crafting helper control"));this.action=action;visible=false;}
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g,int x,int y,float delta) {}
        @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {defaultButtonNarrationText(output);}
        @Override public void onClick(net.minecraft.client.input.MouseButtonEvent event,boolean doubleClick) {action.run();}
    }
    private static void place(Control control,org.joml.Matrix3x2fc transform,int x,int y,int w,int h) {
        var a=transform.transformPosition(x,y,new org.joml.Vector2f());
        var b=transform.transformPosition(x+w,y+h,new org.joml.Vector2f());
        control.setX((int)Math.floor(Math.min(a.x,b.x)));control.setY((int)Math.floor(Math.min(a.y,b.y)));
        control.setWidth(Math.max(1,(int)Math.ceil(Math.abs(b.x-a.x))));
        control.setHeight(Math.max(1,(int)Math.ceil(Math.abs(b.y-a.y))));
        control.visible=control.active=true;
    }
    private static void activate(int action) {
        if(!tracking()) return;
        if(action<2) {
            UnsClient.STATS.setTextOption("craftHelperAmount",Integer.toString(Math.clamp(amount()+(action==0?-1:1),1,1000000)));
            cacheKey="";
        } else if(action==2) {
            UnsClient.STATS.setTextOption("craftHelperItem","");
            cacheKey="";
            scroll=0;
            expanded.clear();
            hidePanel();
        } else {
            int index=scroll+action-3;
            if(index>=needs.size()) return;
            Need need=needs.get(index);
            if(!canExpand(need)) return;
            if(!expanded.add(need.path())) expanded.remove(need.path());
            rebuildTree();
        }
        UnsClient.STATS.save();
    }
    static void init() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(tracking() && client.gui.screen() instanceof AbstractContainerScreen<?>
                    && SkyblockContext.onSkyblock(client)) refresh();
        });
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof AbstractContainerScreen<?>)) return;
            List<Control> widgets=new ArrayList<>();
            for(int i=0;i<3+LIMIT;i++) {
                final int action=i;
                Control control=new Control(()->activate(action));
                widgets.add(control);
                ((dev.uns.client.mixin.ScreenWidgetAccessor)screen).uns$addRenderableWidget(control);
            }
            ScreenEvents.afterForeground(screen).register((s,g,mx,my,dt)->{
                controls=widgets;
                hidePanel();
                if(tracking() && SkyblockContext.onSkyblock(client)) {
                    drawnScreen=screen;render(g,false);
                }
            });

            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,horizontal,vertical)->{
                if(!tracking()) return true;
                if(screen!=drawnScreen || drawnBounds==null) return true;
                var local=screenToPanel.transformPosition((float)x,(float)y,new org.joml.Vector2f());
                if(local.x<0 || local.x>=WIDTH || local.y<TOP || local.y>=TOP+visibleRows()*rowHeight()) return true;
                scroll=Math.clamp(scroll+(vertical>0?-1:1),0,Math.max(0,needs.size()-visibleRows()));return false;
            });
        });
    }
    private static boolean compact() {return UnsClient.STATS.option("craftHelperLayout",0,2)==1;}
    // Keep the panel identical for every recipe; extra ingredients use the scroll area.
    private static int visibleRows() {return 4;}
    private static int rowHeight() {return compact()?16:ROW;}
    private static int craftDesign() {return HudStyle.designFor(48);}
    private static boolean icons() {return UnsClient.STATS.flag("craftHelperIcons",true);}
    static boolean enabled() {return UnsClient.STATS.flag("craftHelper",false);}
    private static boolean tracking() {
        return enabled() && !UnsClient.STATS.textOption("craftHelperItem","").isBlank();
    }
    private static void hidePanel() {
        drawnScreen=null;
        drawnBounds=null;
        for(Control control:controls) control.visible=control.active=false;
    }
    static void track(String id,int amount,int recipe) {
        UnsClient.STATS.setTextOption("craftHelperItem",id);
        UnsClient.STATS.setTextOption("craftHelperAmount",Integer.toString(Math.max(1,amount)));
        UnsClient.STATS.setOption("craftHelperRecipe",Math.max(0,recipe));
        UnsClient.STATS.setFlag("craftHelper",true);UnsClient.STATS.save();cacheKey="";scroll=0;expanded.clear();
    }
    private static String target() {
        String value=UnsClient.STATS.textOption("craftHelperItem","").strip();
        String resolved=SkyBlockItemsRepo.INSTANCE.getIdByName(value);
        return resolved==null || resolved.isBlank()?value.toUpperCase(Locale.ROOT).replace(' ','_'):resolved;
    }
    private static int amount() {
        try {return Math.clamp(Integer.parseInt(UnsClient.STATS.textOption("craftHelperAmount","1").strip()),1,1000000);}
        catch(NumberFormatException ex) {return 1;}
    }
    private static void refresh() {
        String id=target();int amount=amount();
        var recipes=RecipeBrowserData.recipes(id);
        int index=UnsClient.STATS.option("craftHelperRecipe",0,Math.max(1,recipes.size()));
        String key=id+"|"+amount+"|"+index+"|"+recipes.size();
        if(!key.equals(cacheKey)) {
            cacheKey=key;scroll=0;
            Map<String,Need> combined=new LinkedHashMap<>();
            if(!recipes.isEmpty()) for(var ingredient:recipes.get(index).ingredients()) {
                if(ingredient.id().isBlank()) continue;
                String item=ingredient.id().replace('-',':');
                long count=(long)ingredient.count()*recipes.get(index).batches(amount);
                Need prior=combined.get(item);
                combined.put(item,new Need(item,ingredient.stack(),count+(prior==null?0:prior.required())));
            }
            roots=List.copyOf(combined.values());rebuildTree();
        }
        long now=System.nanoTime();
        if(now-refreshedAt<1_000_000_000L) return;
        refreshedAt=now;owned.clear();
        var player=Minecraft.getInstance().player;if(player==null) return;
        var entries=new ArrayList<>(ItemSearchData.collect(Minecraft.getInstance(),true));
        useOpenStorage(entries);
        // Count materials held by the cursor while splitting or transferring stacks.
        ItemSearchData.add(entries,player.containerMenu.getCarried(),ItemSearchData.Source.INVENTORY,"Cursor",null);
        for(var entry:entries) {
            if(entry.source()==ItemSearchData.Source.FORGE) continue; // Future forge output is not owned material yet.
            String item=SackValues.id(entry.stack()).replace('-',':');
            if(!item.isBlank()) owned.merge(item,entry.count(),Long::sum);
        }
    }
    /** Replace the cached page, rather than adding it again alongside its live contents. */
    private static void useOpenStorage(List<ItemSearchData.Entry> entries) {
        if(!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        String title=screen.getTitle().getString().replaceAll("§.","").strip();
        var backpack=java.util.regex.Pattern.compile("(?i).*Backpack.*\\(Slot #?(\\d+)\\).*").matcher(title);
        var ender=java.util.regex.Pattern.compile("(?i)^Ender Chest(?: Page)?\\s*[\\(]?([0-9]+)(?:[/0-9 ]*\\))?.*$").matcher(title);
        ItemSearchData.Source source;
        String location;
        if(backpack.matches()) {source=ItemSearchData.Source.BACKPACKS;location="Backpack "+backpack.group(1);}
        else if(ender.matches()) {source=ItemSearchData.Source.ENDERCHEST;location="Ender Chest "+ender.group(1);}
        else return;
        int size=screen.getMenu().slots.size()-36;
        if(size<=0) return;
        entries.removeIf(entry->entry.source()==source && entry.location().equals(location));
        for(int i=0;i<size;i++) ItemSearchData.add(entries,screen.getMenu().getSlot(i).getItem(),source,location,null);
    }
    private static void rebuildTree() {
        List<Need> visible=new ArrayList<>();
        for(Need root:roots) appendTree(root,visible,new HashSet<>());
        needs=List.copyOf(visible);
        scroll=Math.clamp(scroll,0,Math.max(0,needs.size()-visibleRows()));
    }
    private static boolean canExpand(Need need) {
        if(need.depth()>=6) return false;
        var recipes=RecipeBrowserData.recipes(need.id());
        if(recipes.isEmpty()) return false;
        Set<String> ancestors=new HashSet<>(Arrays.asList(need.path().split("/")));
        ancestors.add(target());
        boolean hasItems=false;
        for(var ingredient:recipes.getFirst().ingredients()) {
            if(ingredient.id().isBlank()) continue;
            hasItems=true;
            if(ancestors.contains(ingredient.id().replace('-',':'))) return false;
        }
        return hasItems;
    }
    private static void appendTree(Need need,List<Need> visible,Set<String> visiting) {
        visible.add(need);
        if(!canExpand(need) || !expanded.contains(need.path()) || !visiting.add(need.id())) return;
        var recipes=RecipeBrowserData.recipes(need.id());
        if(!recipes.isEmpty()) {
            Map<String,Need> children=new LinkedHashMap<>();
            for(var ingredient:recipes.getFirst().ingredients()) {
                if(ingredient.id().isBlank()) continue;
                String id=ingredient.id().replace('-',':');
                Need previous=children.get(id);
                long multiplier=Math.max(1,ingredient.count());
                long batches=recipes.getFirst().batches(need.required());
                long count=batches>Long.MAX_VALUE/multiplier?Long.MAX_VALUE:batches*multiplier;
                if(previous!=null) count=count>Long.MAX_VALUE-previous.required()?Long.MAX_VALUE:count+previous.required();
                children.put(id,new Need(id,ingredient.stack(),count,need.depth()+1,need.path()+"/"+id));
            }
            for(Need child:children.values()) appendTree(child,visible,visiting);
        }
        visiting.remove(need.id());
    }
    static HudLayout.Bounds bounds(int w,int h) {
        refresh();int height=TOP+visibleRows()*rowHeight()+18;
        var b=HudLayout.bounds(15,w,h,WIDTH,height);
        if(UnsClient.STATS.hasHudPosition(15)) return b;
        float scale=Math.min(b.width()/(float)WIDTH,Math.max(70,w/2f-104)/WIDTH);
        int bw=Math.round(WIDTH*scale),bh=Math.round(height*scale);
        return new HudLayout.Bounds(Math.max(8,w/2-88-bw-8),Math.max(8,(h-bh)/2),bw,bh);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {draw(g,b,true);}
    private static void render(GuiGraphicsExtractor g,boolean preview) {
        refresh();drawnBounds=bounds(g.guiWidth(),g.guiHeight());
        drawnHeight=TOP+visibleRows()*rowHeight()+18;
        draw(g,drawnBounds,preview);
    }
    private static void drawQuantity(GuiGraphicsExtractor g,int color) {
        var font=Minecraft.getInstance().font;
        int center=WIDTH/2;
        g.fill(center-47,37,center-29,53,0xff353535);
        g.fill(center+29,37,center+47,53,0xff353535);
        g.text(font,"-",center-40,41,0xffff5555,false);
        g.text(font,"+",center+35,41,0xff55ff55,false);
        String text=Integer.toString(amount());
        g.text(font,text,center-font.width(text)/2,41,color,false);
    }
    private static void drawCompact(GuiGraphicsExtractor g,List<Need> rows,int height,boolean preview) {
        var font=Minecraft.getInstance().font;
        HudStyle.graphicsFrame(g,0,0,WIDTH,height);
        if(!target().isBlank()) {
            g.text(font,"Untrack",WIDTH-61,9,0xffff5555,false);
        }
        var output=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(target());
        if(icons() && !output.isEmpty()) g.item(output,7,22);
        Component title=output.isEmpty()?Component.literal("Choose a recipe"):output.getHoverName();
        g.text(font,font.split(title,WIDTH-42).getFirst(),icons()?29:9,25,0xffffffff,false);
        drawQuantity(g,0xffeeeeee);
        int end=Math.min(rows.size(),scroll+visibleRows());
        for(int i=scroll;i<end;i++) {
            Need need=rows.get(i);int y=TOP+(i-scroll)*rowHeight();
            long have=preview?80:owned.getOrDefault(need.id(),0L);
            int color=have==0?0xffff5555:have<need.required()?0xffffaa00:0xff55ff55;
            int indent=Math.min(need.depth(),4)*8;
            String count=String.format(Locale.US,"%,d/%,d",have,need.required());
            int countX=WIDTH-28-font.width(count);
            g.text(font,count,countX,y+2,color,false);
            Component name=need.stack().isEmpty()?Component.literal(need.id().replace('_',' ')):need.stack().getHoverName();
            int nameX=9+indent;
            g.text(font,font.split(name,Math.max(10,countX-nameX-5)).getFirst(),nameX,y+2,0xffffffff,false);
            drawExpand(g,need,y);
        }
        drawScroll(g,rows.size());
        if(rows.isEmpty()) g.text(font,"Track a recipe in /uns items",9,TOP+4,0xffaaaaaa,false);
        g.text(font,rows.size()>visibleRows()?"Scroll for more ingredients":"All synced storage",8,height-13,0xffaaaaaa,false);
    }
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,boolean preview) {
        HudStyle.use(48);
        var font=Minecraft.getInstance().font;
        List<Need> rows=needs;
        if(preview && rows.isEmpty()) rows=List.of(new Need("MITHRIL",new ItemStack(net.minecraft.world.item.Items.PRISMARINE_CRYSTALS),160));
        int height=TOP+visibleRows()*rowHeight()+18;
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)WIDTH,b.height()/(float)height);
        if(!preview) {
            screenToPanel.set(pose).invert();
            if(controls.size()==3+LIMIT && !target().isBlank()) {
                place(controls.get(0),pose,WIDTH/2-47,37,18,16);
                place(controls.get(1),pose,WIDTH/2+29,37,18,16);
                place(controls.get(2),pose,WIDTH-65,5,57,15);
                for(int i=0;i<visibleRows() && scroll+i<needs.size();i++) {
                    Need need=needs.get(scroll+i);
                    if(canExpand(need))
                        place(controls.get(3+i),pose,WIDTH-25,TOP+i*rowHeight(),19,rowHeight());
                }
            }
        }
        if(compact()) {drawCompact(g,rows,height,preview);pose.popMatrix();return;}
        HudStyle.graphicsFrame(g,0,0,WIDTH,height);
        g.text(font,"Crafting Helper",8,8,HudStyle.design()!=1?0xffeeeeee:0xff404040,false);
        if(!target().isBlank()) {
            g.fill(WIDTH-65,5,WIDTH-8,20,0xff777777);
            g.fill(WIDTH-64,6,WIDTH-9,19,0xffa0a0a0);
            g.text(font,"Untrack",WIDTH-60,9,0xffffffff,false);
        }
        ItemStack output=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(target());
        Component title=output.isEmpty()?Component.literal("Choose a recipe to track"):output.getHoverName();
        if(icons() && !output.isEmpty()) g.item(output,8,23);
        g.text(font,font.split(title,WIDTH-40).getFirst(),icons()?29:8,25,0xff404040,false);
        drawQuantity(g,HudStyle.design()!=1?0xffeeeeee:0xff505050);
        int end=Math.min(rows.size(),scroll+visibleRows());
        for(int i=scroll;i<end;i++) {
            Need need=rows.get(i);int y=TOP+(i-scroll)*rowHeight();
            long have=preview?80:owned.getOrDefault(need.id(),0L);
            int color=have==0?0xffdd3333:have<need.required()?0xffff9900:0xff208020;
            int indent=Math.min(need.depth(),5)*16;
            if(indent>0) {
                g.fill(indent-1,y-2,indent,y+ROW/2,0xff777777);
                g.fill(indent-1,y+ROW/2,indent+6,y+ROW/2+1,0xff777777);
            }
            g.fill(6+indent,y,WIDTH-6,y+ROW-2,HudStyle.design()==3?0x308b8b8b:0xff8b8b8b);
            g.fill(7+indent,y+1,WIDTH-7,y+ROW-3,HudStyle.design()==3?0x30252525:0xff252525);
            if(icons() && !need.stack().isEmpty()) g.item(need.stack(),9+indent,y+6);
            Component name=need.stack().isEmpty()?Component.literal(need.id().replace('_',' ')):need.stack().getHoverName();
            int nameX=(icons()?29:9)+indent;
            g.text(font,font.split(name,WIDTH-nameX-40).getFirst(),nameX,y+3,0xffffffff,false);
            String count=String.format(Locale.US,"%,d / %,d",have,need.required());
            g.text(font,count,(icons()?29:9)+indent,y+15,color,false);
            int x=WIDTH-36;
            if(have>=need.required()) {g.fill(x,y+12,x+3,y+16,color);g.fill(x+3,y+14,x+6,y+18,color);g.fill(x+6,y+8,x+9,y+16,color);}
            else if(have==0) for(int j=0;j<7;j++) {g.fill(x+j,y+9+j,x+j+2,y+11+j,color);g.fill(x+6-j,y+9+j,x+8-j,y+11+j,color);}
            else g.fill(x,y+12,x+9,y+15,color);
            drawExpand(g,need,y+7);
        }
        drawScroll(g,rows.size());
        if(rows.isEmpty()) g.text(font,"Open /uns items and track a recipe.",8,TOP+8,0xff404040,false);
        g.text(font,rows.size()>visibleRows()?"Scroll for more ingredients":"All synced storage",8,height-13,HudStyle.design()!=1?0xffaaaaaa:0xff505050,false);
        pose.popMatrix();
    }
    private static void drawExpand(GuiGraphicsExtractor g,Need need,int y) {
        if(!canExpand(need)) return;
        int x=WIDTH-17,color=0xffaaaaee;
        if(expanded.contains(need.path())) {
            for(int i=0;i<4;i++) g.fill(x-3+i,y+4+i,x+4-i,y+5+i,color);
        } else for(int i=0;i<4;i++) g.fill(x-1+i,y+2+i,x+i,y+9-i,color);
    }
    private static void drawScroll(GuiGraphicsExtractor g,int count) {
        if(count<=visibleRows()) return;
        int height=visibleRows()*rowHeight()-2;
        int thumb=Math.max(12,height*visibleRows()/count);
        int y=TOP+(height-thumb)*scroll/Math.max(1,count-visibleRows());
        g.fill(WIDTH-6,TOP,WIDTH-3,TOP+height,0xff555555);
        g.fill(WIDTH-6,y,WIDTH-3,y+thumb,0xffdddddd);
    }
}
