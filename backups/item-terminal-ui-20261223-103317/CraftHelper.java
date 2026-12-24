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
final class CraftHelper {
    private static final int WIDTH=220,TOP=49,ROW=31,LIMIT=8;
    private record Need(String id,ItemStack stack,long required) {}
    private static int scroll;
    private static String cacheKey="";
    private static List<Need> needs=List.of();
    private static long refreshed;
    private static final Map<String,Long> owned=new HashMap<>();
    static void init() {
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof AbstractContainerScreen<?>)) return;
            ScreenEvents.afterForeground(screen).register((s,g,mx,my,dt)->{
                if(enabled() && SkyblockContext.onSkyblock(client)) render(g,false);
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,horizontal,vertical)->{
                if(!enabled()) return true;
                var b=bounds(screen.width,screen.height);
                if(!b.contains(x,y)) return true;
                scroll=Math.clamp(scroll+(vertical>0?-1:1),0,Math.max(0,needs.size()-LIMIT));return false;
            });
        });
    }
    static boolean enabled() {return UnsClient.STATS.flag("craftHelper",false);}
    static void track(String id,int amount,int recipe) {
        UnsClient.STATS.setTextOption("craftHelperItem",id);
        UnsClient.STATS.setTextOption("craftHelperAmount",Integer.toString(Math.max(1,amount)));
        UnsClient.STATS.setOption("craftHelperRecipe",Math.max(0,recipe));
        UnsClient.STATS.setFlag("craftHelper",true);UnsClient.STATS.save();cacheKey="";scroll=0;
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
                long count=(long)ingredient.count()*amount;
                Need prior=combined.get(item);
                combined.put(item,new Need(item,ingredient.stack(),count+(prior==null?0:prior.required())));
            }
            needs=List.copyOf(combined.values());
        }
        long now=System.currentTimeMillis();
        if(now-refreshed<200) return;
        refreshed=now;owned.clear();
        var player=Minecraft.getInstance().player;if(player==null) return;
        for(int i=0;i<player.getInventory().getContainerSize();i++) {
            ItemStack stack=player.getInventory().getItem(i);
            String item=SackValues.id(stack).replace('-',':');
            if(!item.isBlank()) owned.merge(item,(long)stack.getCount(),Long::sum);
        }
        SacksAPI.INSTANCE.getSackItems().forEach((item,count)->{
            if(count!=null) owned.merge(item.replace('-',':'),Math.max(0,count.longValue()),Long::sum);
        });
    }
    static HudLayout.Bounds bounds(int w,int h) {
        refresh();int height=TOP+Math.max(1,Math.min(LIMIT,needs.size()))*ROW+18;
        var b=HudLayout.bounds(15,w,h,WIDTH,height);
        if(UnsClient.STATS.hasHudPosition(15)) return b;
        float scale=Math.min(b.width()/(float)WIDTH,Math.max(70,w/2f-104)/WIDTH);
        int bw=Math.round(WIDTH*scale),bh=Math.round(height*scale);
        return new HudLayout.Bounds(Math.max(8,w/2-88-bw-8),Math.max(8,(h-bh)/2),bw,bh);
    }
    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {draw(g,b,true);}
    private static void render(GuiGraphicsExtractor g,boolean preview) {refresh();draw(g,bounds(g.guiWidth(),g.guiHeight()),preview);}
    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,boolean preview) {
        var font=Minecraft.getInstance().font;
        List<Need> rows=needs;
        if(preview && rows.isEmpty()) rows=List.of(new Need("MITHRIL",new ItemStack(net.minecraft.world.item.Items.PRISMARINE_CRYSTALS),160));
        int height=TOP+Math.max(1,Math.min(LIMIT,rows.size()))*ROW+18;
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(b.width()/(float)WIDTH,b.height()/(float)height);
        g.fill(0,0,WIDTH,height,0xff373737);g.fill(1,1,WIDTH-1,height-1,0xffc6c6c6);
        g.fill(1,1,WIDTH-1,3,0xffffffff);g.fill(1,1,3,height-1,0xffffffff);
        g.fill(3,height-3,WIDTH-1,height-1,0xff555555);g.fill(WIDTH-3,3,WIDTH-1,height-1,0xff555555);
        g.text(font,"Crafting Helper",8,8,0xff404040,false);
        ItemStack output=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(target());
        Component title=output.isEmpty()?Component.literal("Choose a recipe to track"):output.getHoverName();
        if(!output.isEmpty()) g.item(output,8,23);
        g.text(font,font.split(title,WIDTH-40).getFirst(),29,25,0xff404040,false);
        g.text(font,"Quantity: "+amount(),8,39,0xff505050,false);
        int end=Math.min(rows.size(),scroll+LIMIT);
        for(int i=scroll;i<end;i++) {
            Need need=rows.get(i);int y=TOP+(i-scroll)*ROW;
            long have=preview?80:owned.getOrDefault(need.id(),0L);
            int color=have==0?0xffdd3333:have<need.required()?0xffff9900:0xff208020;
            g.fill(6,y,WIDTH-6,y+ROW-2,0xff8b8b8b);g.fill(7,y+1,WIDTH-7,y+ROW-3,0xff252525);
            if(!need.stack().isEmpty()) g.item(need.stack(),9,y+6);
            Component name=need.stack().isEmpty()?Component.literal(need.id().replace('_',' ')):need.stack().getHoverName();
            g.text(font,font.split(name,WIDTH-57).getFirst(),29,y+3,0xffffffff,false);
            String count=String.format(Locale.US,"%,d / %,d",have,need.required());
            g.text(font,count,29,y+15,color,false);
            int x=WIDTH-21;
            if(have>=need.required()) {g.fill(x,y+12,x+3,y+16,color);g.fill(x+3,y+14,x+6,y+18,color);g.fill(x+6,y+8,x+9,y+16,color);}
            else if(have==0) for(int j=0;j<7;j++) {g.fill(x+j,y+9+j,x+j+2,y+11+j,color);g.fill(x+6-j,y+9+j,x+8-j,y+11+j,color);}
            else g.fill(x,y+12,x+9,y+15,color);
        }
        if(rows.isEmpty()) g.text(font,"Open /uns items and track a recipe.",8,TOP+8,0xff404040,false);
        g.text(font,rows.size()>LIMIT?"Scroll for more ingredients":"Inventory + synced sacks",8,height-13,0xff505050,false);
        pose.popMatrix();
    }
}
