package dev.uns.client;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Text-only rare-drop title, mutually exclusive with the rare-drop card mode. */
final class RareDropTitle {
    private static String key="";
    private static long count,start,animationStart;
    private static int duration;
    private static Component name=Component.empty(),price=Component.empty();
    private static String itemId="";
    private static String magicFind="";
    private static String tier="";
    private static long quoteAt;
    static void clear() {key="";start=animationStart=0;count=0;}
    static void show(String dropKey,String detail,ItemStack item,long amount,int milliseconds) {
        show(dropKey,detail,item,amount,milliseconds,"");
    }
    static void show(String dropKey,String detail,ItemStack item,long amount,int milliseconds,String find) {
        show(dropKey,detail,item,amount,milliseconds,find,"RARE DROP!");
    }
    static void show(String dropKey,String detail,ItemStack item,long amount,int milliseconds,String find,String dropTier) {
        long now=System.currentTimeMillis();
        boolean merge=dropKey.equals(key) && (start==0 || now-start<duration);
        count=merge?(count>Long.MAX_VALUE-amount?Long.MAX_VALUE:count+amount):amount;
        key=dropKey;duration=milliseconds;start=merge && start>0?now:0;
        if(!merge) animationStart=0;
        if(!merge || !find.isBlank()) magicFind=find;
        tier=dropTier;
        quoteAt=0;
        name=item.isEmpty()?Component.literal(detail).withColor(0xffffff):item.getHoverName().copy().withStyle(style->style.withBold(false));
        itemId=item.isEmpty()?null:ItemStackExtensionsKt.getApiId(item);
        if(itemId==null || itemId.isBlank()) itemId=SkyBlockItemsRepo.INSTANCE.getIdByName(detail);
        if(itemId==null || itemId.isBlank()) itemId=detail.toUpperCase(Locale.ROOT).replace(' ','_');
    }
    static Double totalPrice(String id,long count,boolean bazaar) {
        if(id==null || id.isBlank()) return null;
        if(bazaar) {var quote=BazaarAPI.INSTANCE.getProduct(id);return quote==null?null:total(quote.getSellPrice(),count);}
        Float quote=ItemData.INSTANCE.getNpcSellPrice(id);return quote==null?null:total(quote.doubleValue(),count);
    }
    static Double total(double unit,long count) {
        double value=unit*count;return unit>0 && count>0 && Double.isFinite(value)?value:null;
    }
    static String priceCaption(Double value) {
        return "("+(value==null?"Price unavailable":new DecimalFormat("#,##0.##",DecimalFormatSymbols.getInstance(Locale.US)).format(value)+" coins")+")";
    }
    static String earnedPriceCaption(Double value) {
        return value==null?priceCaption(null):"(+"+priceCaption(value).substring(1);
    }
    static Component caption(Component item,long amount,String find,Component value) {
        return caption("",item,amount,find,value);
    }
    static Component caption(String dropTier,Component item,long amount,String find,Component value) {
        var text=Component.empty();
        if(!dropTier.isEmpty()) text.append(Component.literal(dropTier+" ").withColor(0xff55ff));
        if(!dropTier.isEmpty()) text.append(Component.literal("("));
        if(amount>1) text.append(Component.literal(amount+"x ").withColor(0xffffff));
        text.append(item);
        if(!dropTier.isEmpty()) text.append(Component.literal(")"));
        if(!find.isBlank())text.append(Component.literal(" ("+find+")").withColor(0x55ffff));
        return text.append(value);
    }
    static void render(GuiGraphicsExtractor g) {render(g,false);}
    static void renderScreenPreview(GuiGraphicsExtractor g) {if(key.equals("preview")) render(g,true);}
    private static void render(GuiGraphicsExtractor g,boolean preview) {
        if(key.isEmpty()) return;
        if(!UnsClient.STATS.flag("dropAlerts",false) || !UnsClient.STATS.flag("dropCard",true) || UnsClient.STATS.option("dropDisplayMode",1,2)!=1) {clear();return;}
        var mc=Minecraft.getInstance();
        if(mc.player==null || !SkyblockContext.onSkyblock(mc)) {clear();return;}
        if(mc.gui.screen()!=null && !preview || mc.gui.hud.isHidden() || CompletedCommission.titleVisible()) return;
        long now=System.currentTimeMillis();if(start==0) start=now;if(animationStart==0) animationStart=now;
        if(now-start>=duration) {clear();return;}
        HudStyle.use(21);
        boolean bazaar=UnsClient.STATS.option("dropPriceSource",0,2)==1;
        if(now-quoteAt>=500) {
            Double value=totalPrice(itemId,count,bazaar);
            price=Component.literal(" "+earnedPriceCaption(value)).withColor(value==null?0xaaaaaa:0xffaa00);
            quoteAt=now;
        }
        var title=caption(tier,name,count,magicFind,price);
        float size=1+.5f*UnsClient.STATS.option("dropSize",0,4);
        float titleScale=Math.min(2.4f*size,(g.guiWidth()-24f)/Math.max(1,mc.font.width(HudFont.styled(title))));
        int y=Math.round(g.guiHeight()*.37f);
        var motion=DropTitleMotion.at(now-animationStart,duration-(now-start),UnsClient.STATS.flag("dropTitleAnimation",true));
        if(motion.alpha()>=.02f) draw(g,title,y+Math.round(motion.y()),titleScale*motion.scale(),motion.alpha());
    }
    private static void draw(GuiGraphicsExtractor g,Component text,int y,float scale,float alpha) {
        var font=Minecraft.getInstance().font;var label=HudFont.styled(text);var pose=g.pose();
        pose.pushMatrix();pose.translate(g.guiWidth()/2f,y);pose.scale(scale);
        try {HudFont.draw(g,font,label,-font.width(label)/2,0,(Math.round(alpha*255)<<24)|0xffffff,true);}finally {pose.popMatrix();}
    }
    private RareDropTitle() {}
}
