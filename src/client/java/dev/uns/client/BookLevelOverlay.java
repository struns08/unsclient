package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockEnchantmentsRepo;

/** Matching enchant-colored code and level at a shared size; quantity sits above them. */
public final class BookLevelOverlay {
    private record Cached(CustomData data,ItemLore lore,Component name,ItemEnchantments stored,BookLevelRules.Enchant enchant,Style style,long at) {}
    private static final Map<ItemStack,Cached> CACHE=new WeakHashMap<>();
    private static BookLevelRules.Enchant enchant(ItemStack stack) {
        var data=stack.get(DataComponents.CUSTOM_DATA);var lore=stack.get(DataComponents.LORE);
        var name=stack.getHoverName();var stored=stack.get(DataComponents.STORED_ENCHANTMENTS);
        var cached=CACHE.get(stack);long now=System.currentTimeMillis();
        if(cached!=null&&cached.data==data&&cached.lore==lore&&cached.name==name&&cached.stored==stored
                && now-cached.at<(cached.enchant.level()>0?5000:1000)) return cached.enchant;
        var result=BookLevelRules.NONE;
        if(data!=null) {
            var tag=data.copyTag();
            if(tag.contains("ExtraAttributes")) tag=tag.getCompoundOrEmpty("ExtraAttributes");
            var enchants=tag.getCompoundOrEmpty("enchantments");
            for(String key:enchants.keySet()) result=BookLevelRules.choose(result,new BookLevelRules.Enchant(key,BookLevelRules.valid(enchants.getIntOr(key,0))));
        }
        var lines=new ArrayList<String>();lines.add(name.getString());
        if(lore!=null)for(var line:lore.lines())lines.add(line.getString());
        var display=BookLevelRules.enchantFromText(lines,n->SkyBlockEnchantmentsRepo.INSTANCE.getFromName(n)!=null);
        // Prefer the actual game enchant name when it matches the metadata's level.
        if(result.level()==0 || display.level()==result.level()) result=display;
        if(result.level()==0&&stored!=null) for(var e:stored.entrySet()) result=BookLevelRules.choose(result,
            new BookLevelRules.Enchant(e.getKey().value().description().getString(),BookLevelRules.valid(e.getIntValue())));
        // Bound the weak cache as well, so huge recipe catalogs cannot keep growing it.
        if(CACHE.size()>1024)CACHE.clear();
        Style style=Style.EMPTY.withColor(result.name().toLowerCase(Locale.ROOT).startsWith("ultimate")?0xff55ff:0x5555ff);
        if(lore!=null)for(var line:lore.lines()) {
            final String wanted=result.name().replace('_',' ');
            var match=BookLevelRules.enchantFromText(List.of(line.getString()),n->n.equalsIgnoreCase(wanted));
            if(match.level()==result.level() && match.level()>0) {style=firstStyle(line,style);break;}
        }
        CACHE.put(stack,new Cached(data,lore,name,stored,result,style,now));return result;
    }
    private static Style firstStyle(Component text,Style fallback) {
        Style[] result={fallback};boolean[] found={false};
        text.visit((s,part)->{
            if(!found[0]&&!part.isBlank()&&s.getColor()!=null) {result[0]=s;found[0]=true;}
            return Optional.empty();
        },Style.EMPTY);
        if(!found[0]) {
            String raw=text.getString();
            for(int i=0;i+1<raw.length();i++)if(raw.charAt(i)=='§') {
                var color=net.minecraft.ChatFormatting.getByCode(raw.charAt(i+1));
                if(color!=null&&"0123456789abcdef".indexOf(Character.toLowerCase(raw.charAt(i+1)))>=0) {result[0]=fallback.withColor(color);break;}
            }
        }
        return result[0].withItalic(false);
    }
    private static boolean active(ItemStack stack) {
        return stack.is(Items.ENCHANTED_BOOK)&&GlowingEnchants.enabled()&&UnsClient.STATS.flag("bookLevelNumbers",true)
            && SkyblockContext.onSkyblock(Minecraft.getInstance());
    }
    /** Keep the white quantity at the upper-right, clear of both bottom labels. */
    public static int countY(ItemStack stack,int y) {return active(stack)&&enchant(stack).level()>0?y-9:y;}
    public static void draw(GuiGraphicsExtractor g,Font font,ItemStack stack,int x,int y,String amount) {
        if(!active(stack))return;
        var e=enchant(stack);if(e.level()<=0)return;
        var cached=CACHE.get(stack);
        Style base=cached==null?Style.EMPTY.withColor(0x5555ff):cached.style;
        // Use the same maximum-tier/ultimate styling as the actual enchant tooltip.
        Component enchantLine=Component.literal(e.name().replace('_',' ')+" "+e.level()).setStyle(base);
        Style style=firstStyle(GlowingEnchants.recolor(enchantLine),base);
        var number=Component.literal(Integer.toString(e.level())).setStyle(style);
        var code=Component.literal(BookLevelRules.shortCode(e.name())).setStyle(style);
        int nw=font.width(number),cw=font.width(code);
        float scale=Math.min(1f,16f/Math.max(1,nw+cw+(cw>0?2:0)));
        var pose=g.pose();pose.pushMatrix();pose.translate(x,y+18-9*scale);pose.scale(scale,scale);
        if(cw>0)g.text(font,code,0,0,0xffffffff,true);
        g.text(font,number,Math.round(17/scale)-nw,0,0xffffffff,true);pose.popMatrix();
    }
    private BookLevelOverlay() {}
}
