package dev.uns.client;

import java.util.*;
import dev.uns.client.mixin.ContainerSlotClickAccessor;
import dev.uns.client.mixin.RecipeBookAccessor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import static dev.uns.client.CraftPanelLayout.TOP;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Inventory-side recipe checklist, using current inventory and synced sack counts. */
public final class CraftHelper {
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
    private static CraftPanelLayout drawn;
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
            if(!(screen instanceof AbstractContainerScreen<?> container)) return;
            List<Control> widgets=new ArrayList<>();
            for(int i=0;i<3+CraftPanelLayout.MAX_ROWS;i++) {
                final int action=i;
                Control control=new Control(()->activate(action));
                widgets.add(control);
                ((dev.uns.client.mixin.ScreenWidgetAccessor)screen).uns$addRenderableWidget(control);
            }
            ScreenEvents.afterForeground(screen).register((s,g,mx,my,dt)->{
                controls=widgets;
                hidePanel();
                if(tracking() && SkyblockContext.onSkyblock(client)) {
                    refresh();
                    drawnScreen=screen;
                    drawn=layout(container,g.guiWidth(),g.guiHeight());
                    scroll=Math.clamp(scroll,0,drawn.maxScroll(needs.size()));
                    draw(g,drawn,false,mx,my);
                }
            });

            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,horizontal,vertical)->{
                if(!tracking()) return true;
                if(screen!=drawnScreen || drawn==null || vertical==0 || drawn.maxScroll(needs.size())==0) return true;
                var local=screenToPanel.transformPosition((float)x,(float)y,new org.joml.Vector2f());
                if(!drawn.overRows(local.x,local.y)) return true;
                scroll=Math.clamp(scroll+(vertical>0?-1:1),0,drawn.maxScroll(needs.size()));return false;
            });
        });
    }
    private static boolean compact() {return UnsClient.STATS.option("craftHelperLayout",0,2)==1;}
    static boolean enabled() {return UnsClient.STATS.flag("craftHelper",false);}
    private static boolean tracking() {
        return enabled() && !UnsClient.STATS.textOption("craftHelperItem","").isBlank();
    }
    private static void hidePanel() {
        drawnScreen=null;
        drawn=null;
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
        if(drawn!=null) scroll=Math.clamp(scroll,0,drawn.maxScroll(needs.size()));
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
    private static CraftPanelLayout layout(AbstractContainerScreen<?> screen,int w,int h) {
        int left=(w-176)/2,top=(h-166)/2,right=left+176,bottom=top+166;
        boolean bookOpen=false;
        if(screen!=null) {
            var container=(ContainerSlotClickAccessor)screen;
            left=container.uns$leftPos();
            right=left+container.uns$imageWidth();
            top=container.uns$topPos();
            bottom=top+container.uns$imageHeight();
            for(var child:screen.children()) {
                if(!(child instanceof RecipeBookComponent<?> book) || !book.isVisible()) continue;
                bookOpen=true;
                var access=(RecipeBookAccessor)book;
                left=access.uns$bookX();
                right=Math.max(right,left+RecipeBookComponent.IMAGE_WIDTH);
                top=Math.min(top,(h-RecipeBookComponent.IMAGE_HEIGHT)/2);
                bottom=Math.max(bottom,(h+RecipeBookComponent.IMAGE_HEIGHT)/2);
                break;
            }
        }
        var stats=UnsClient.STATS;
        boolean saved=stats.hasHudPosition(15);
        return CraftPanelLayout.fit(w,h,needs.size(),compact(),stats.hudScale(15),
            saved?stats.hudPosition(15,true):-1,saved?stats.hudPosition(15,false):-1,
            new CraftPanelLayout.Area(left,top,right,bottom),bookOpen);
    }

    static HudLayout.Bounds bounds(int w,int h) {
        refresh();
        var b=layout(null,w,h);
        return new HudLayout.Bounds(b.x(),b.y(),b.width(),b.height());
    }

    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {
        draw(g,layout(null,g.guiWidth(),g.guiHeight()),true,-1,-1);
    }

    private record Colors(int ink,int muted,int card,int inset,int hover,int ready,int partial,int missing) {}
    private static final Colors LIGHT=new Colors(0xff202631,0xff444d5a,0xffe1e3e6,0xffb5bac0,
        0xfff8fafc,0xff106b4c,0xff985206,0xffae3539);
    private static final Colors DARK=new Colors(0xfff2f5f9,0xffb4bdc9,0xff21252c,0xff454c57,
        0xff353e4a,0xff68dfae,0xffffc16e,0xffff858b);
    private static final Colors GLASS=new Colors(0xfff7f9ff,0xffd2dbe8,0x99141b25,0x65a5b8d2,
        0xc838475b,0xff78edc0,0xffffd18b,0xffff9c9c);

    private static String fit(Font font,String text,int width) {
        if(font.width(text)<=width) return text;
        if(width<font.width("…")) return "";
        return font.plainSubstrByWidth(text,width-font.width("…"))+"…";
    }

    private static String shortCount(long value) {
        if(value<1000) return Long.toString(value);
        double n=value;
        int unit=0;
        while(n>=1000 && unit<6) {n/=1000;unit++;}
        return String.format(Locale.ROOT,n<10?"%.1f%c":"%.0f%c",n," KMBTQE".charAt(unit));
    }

    private static void button(GuiGraphicsExtractor g,int action,int x,int y,int width,String text,int color,
                               Colors c,boolean preview,float mx,float my) {
        if(!preview) place(controls.get(action),g.pose(),x,y,width,15);
        boolean hover=mx>=x && mx<x+width && my>=y && my<y+15;
        g.fill(x,y,x+width,y+15,hover?c.hover:c.card);
        g.fill(x,y+14,x+width,y+15,hover?color:c.inset);
        var font=Minecraft.getInstance().font;
        g.text(font,text,x+(width-font.width(text))/2,y+3,color,false);
    }

    private static void draw(GuiGraphicsExtractor g,CraftPanelLayout b,boolean preview,int mouseX,int mouseY) {
        var font=Minecraft.getInstance().font;
        int design=HudStyle.designFor(48);
        var c=design==1?LIGHT:design==2?DARK:GLASS;
        int w=b.contentWidth(),height=b.contentHeight(),row=b.rowHeight();
        boolean compact=compact();
        List<Need> rows=needs;
        if(preview && rows.isEmpty()) rows=List.of(new Need("MITHRIL",new ItemStack(net.minecraft.world.item.Items.PRISMARINE_CRYSTALS),160));
        int start=preview?0:scroll;
        int end=Math.min(rows.size(),start+b.rows());
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(b.x(),b.y());
        pose.scale(b.width()/(float)w,b.height()/(float)height);
        var mouse=new org.joml.Vector2f(-1,-1);
        if(!preview) screenToPanel.set(pose).invert().transformPosition(mouseX,mouseY,mouse);
        HudStyle.graphicsFrame(g,0,0,w,height,design,1f);

        String id=target();
        var output=id.isBlank()?ItemStack.EMPTY:SkyBlockItemsRepo.INSTANCE.getItemStack(id);
        boolean icon=output!=null && !output.isEmpty();
        int titleX=icon?35:10;
        if(icon) {
            g.fill(9,8,30,29,c.card);
            g.item(output,12,10);
        }
        g.text(font,fit(font,"Crafting Helper",w-titleX-64),titleX,8,c.muted,false);
        String title=!icon?(id.isBlank()?"Choose a recipe":id.replace('_',' ')):output.getHoverName().getString();
        String shown=fit(font,title,w-titleX-10);
        g.text(font,shown,titleX,21,c.ink,false);
        if(!shown.equals(title) && mouse.x>=titleX && mouse.x<w && mouse.y>=19 && mouse.y<31)
            g.setTooltipForNextFrame(Component.literal(title),mouseX,mouseY);
        if(!id.isBlank()) button(g,2,w-60,5,51,"Untrack",c.missing,c,preview,mouse.x,mouse.y);
        button(g,0,9,35,17,"-",c.ink,c,preview,mouse.x,mouse.y);
        button(g,1,74,35,17,"+",c.ink,c,preview,mouse.x,mouse.y);
        String quantity=Integer.toString(amount());
        g.text(font,quantity,50-font.width(quantity)/2,38,c.ink,false);

        int complete=0;
        var materials=preview && roots.isEmpty()?rows:roots;
        for(var need:materials) if((preview?80:owned.getOrDefault(need.id(),0L))>=need.required()) complete++;
        if(!materials.isEmpty()) {
            boolean ready=complete==materials.size();
            String summary=complete+" / "+materials.size()+" ready";
            if(font.width(summary)>w-106) summary=complete+"/"+materials.size();
            g.text(font,summary,w-10-font.width(summary),38,ready?c.ready:c.muted,false);
            g.fill(9,53,w-9,55,c.inset);
            if(complete>0) g.fill(9,53,9+(w-18)*complete/materials.size(),55,c.ready);
        }

        for(int i=start;i<end;i++) {
            var need=rows.get(i);
            int y=TOP+(i-start)*row;
            long have=preview?80:owned.getOrDefault(need.id(),0L);
            int color=have>=need.required()?c.ready:have>0?c.partial:c.missing;
            int indent=Math.min(need.depth(),5)*(w<200?6:10);
            boolean expand=canExpand(need);
            boolean hover=mouse.x>=7 && mouse.x<w-8 && mouse.y>=y && mouse.y<y+row-1;
            if(!preview && expand) place(controls.get(3+i-start),pose,7+indent,y,w-16-indent,row-1);
            if(indent>0) {
                g.fill(3+indent,y-2,4+indent,y+row/2,c.inset);
                g.fill(3+indent,y+row/2,7+indent,y+row/2+1,c.inset);
            }
            g.fill(7+indent,y,w-8,y+row-1,hover && expand?c.hover:c.card);
            g.fill(7+indent,y,9+indent,y+row-1,color);
            int nameX=13+indent;
            if(!need.stack().isEmpty()) {
                g.item(need.stack(),nameX,y+(row-16)/2);
                nameX+=20;
            }
            int right=w-(expand?26:14);
            String name=need.stack().isEmpty()?need.id().replace('_',' '):need.stack().getHoverName().getString();
            String exact=String.format(Locale.US,"%,d / %,d",have,need.required());
            String count=font.width(exact)>(right-nameX)*(compact?.52f:.72f)
                ?shortCount(have)+"/"+shortCount(need.required()):exact;
            int countX=compact?right-font.width(count):nameX;
            int nameWidth=(compact?countX-5:right)-nameX;
            String label=fit(font,name,nameWidth);
            g.text(font,label,nameX,y+(compact?4:3),c.ink,false);
            g.text(font,count,countX,y+(compact?4:14),color,false);
            if(!compact) {
                int bar=Math.min(50,right-nameX-font.width(count)-8);
                if(bar>=20) {
                    g.fill(right-bar,y+17,right,y+20,c.inset);
                    int filled=(int)Math.round(bar*Math.min(1,have/(double)Math.max(1,need.required())));
                    if(filled>0) g.fill(right-bar,y+17,right-bar+filled,y+20,color);
                }
            }
            if(expand) {
                int x=w-17,cy=y+row/2;
                g.fill(x-3,cy-1,x+4,cy+1,c.muted);
                if(!expanded.contains(need.path())) g.fill(x,cy-4,x+2,cy+3,c.muted);
            }
            if(hover && (!label.equals(name) || !count.equals(exact)))
                g.setComponentTooltipForNextFrame(font,List.of(Component.literal(name),Component.literal(exact)),mouseX,mouseY);
        }
        if(rows.isEmpty()) g.text(font,fit(font,"Choose a recipe in /uns items",w-20),10,TOP+8,c.muted,false);
        if(rows.size()>b.rows()) {
            int track=b.rows()*row-1,thumb=Math.max(10,track*b.rows()/rows.size());
            int y=TOP+(track-thumb)*start/b.maxScroll(rows.size());
            g.fill(w-6,TOP,w-4,TOP+track,c.inset);
            g.fill(w-6,y,w-4,y+thumb,c.muted);
            String range=(start+1)+"–"+end+" / "+rows.size();
            g.text(font,range,w-10-font.width(range),height-14,c.muted,false);
        }
        g.text(font,w<200?"All storage":"All synced storage",10,height-14,c.muted,false);
        pose.popMatrix();
    }
}
