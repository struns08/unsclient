package dev.uns.client;

import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** LEGIT NotificationManager's 500ms slide/fade flow, with independent item cards. */
final class ForgeNotifications {
    private record Item(String name,ItemStack stack) {}
    private static final ForgeToastQueue<Item> QUEUE=new ForgeToastQueue<>();
    static void clear() {QUEUE.clear();}
    static void retain(Map<String,Integer> counts) {QUEUE.retainCounts(counts);}
    static void show(String name,int count,ItemStack stack) {
        if(!UnsClient.STATS.flag("forgeReminderCards",true)) return;
        int duration=(UnsClient.STATS.option("forgeCardDuration",1,4)+3)*1000;
        QUEUE.show(name,count,new Item(name,stack.isEmpty()?new ItemStack(Items.FURNACE):stack.copy()),System.currentTimeMillis(),duration);
    }
    static void render(GuiGraphicsExtractor g,net.minecraft.client.DeltaTracker delta) {
        var client=Minecraft.getInstance();
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        if(!UnsClient.STATS.flag("forgeAlerts",false) || !UnsClient.STATS.flag("forgeReminderCards",true)) {clear();return;}
        long now=System.currentTimeMillis();var cards=QUEUE.visible(now);
        if(client.player==null || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        boolean motion=UnsClient.STATS.flag("forgeCardAnimation",true) && UnsClient.STATS.flag("uiAnimations",true);
        int selection=UnsClient.STATS.option("forgeCardDesign",0,5);
        int style=selection==0?HudStyle.defaultDesign():selection-1,height=44,index=0;
        var font=client.font;
        for(var card:cards) {
            Component name=Component.literal(card.count+"x "+card.item.name());
            int width=Math.min(Math.max(190,font.width(name)+47),Math.max(60,g.guiWidth()-16));
            float progress=motion?Math.clamp(Math.min((now-card.started)/400f,(card.expires-now)/350f),0f,1f):1f;
            float animated=1-(float)Math.pow(1-progress,3);
            int x=Math.round(g.guiWidth()-width-8+(width+16)*(1-animated));
            int y=Math.round(g.guiHeight()-height-10-index++*(height+6)+8*(1-animated));
            if(y<4) break;
            int alpha=Math.round(255*animated),text=style==1?0xff303030:0xffffffff;
            if(alpha<=4) continue;
            if(style!=0) HudStyle.graphicsFrame(g,x,y,width,height,style,animated);
            else {
            int bg=0xb4000000;
            bg=(Math.round((bg>>>24)*animated)<<24)|(bg&0xffffff);
            g.fill(x,y,x+width,y+height,bg);
            int border=(Math.round((style==3?48:180)*animated)<<24)|(style==1?0x555555:0xffffff);
            g.fill(x,y,x+width,y+1,border);g.fill(x,y+height-1,x+width,y+height,border);
            g.fill(x,y,x+1,y+height,border);g.fill(x+width-1,y,x+width,y+height,border);
            }
            g.text(font,Component.literal("FORGE DONE").withStyle(net.minecraft.ChatFormatting.BOLD),
                x+9,y+7,(alpha<<24)|(Ui.ACCENT&0xffffff),false);
            g.item(card.item.stack(),x+8,y+21);
            var line=font.split(name,Math.max(1,width-38)).getFirst();
            g.text(font,line,x+29,y+25,(alpha<<24)|(text&0xffffff),style==0);
        }
    }
    private ForgeNotifications() {}
}
