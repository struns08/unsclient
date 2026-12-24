package dev.uns.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Clickable /gfs link shown after a server-confirmed Supercraft message. */
final class SupercraftSackGrab {
    private static final Pattern CRAFTED=Pattern.compile("(?i)^You Supercrafted\\s+(.+?)(?:\\s+x([\\d,]+))?!$");
    private SupercraftSackGrab() {}

    static void chat(String raw) {
        if(!UnsClient.STATS.flag("supercraftSackGrab",false) || Minecraft.getInstance().player==null) return;
        String plain=raw.replaceAll("§.","").replaceAll("\\s+"," ").trim();
        Matcher match=CRAFTED.matcher(plain);
        if(!match.matches()) return;
        String name=match.group(1).trim();
        int amount=1;
        if(match.group(2)!=null) try {amount=Math.max(1,Integer.parseInt(match.group(2).replace(",","")));}
        catch(NumberFormatException ignored) {return;}
        String id=SkyBlockItemsRepo.INSTANCE.getIdByName(name);
        if(id==null || id.isBlank()) return;
        if(SackValues.sackForItem(id).isBlank()) return;
        String command="/gfs "+id.replace('-',':')+" "+amount;
        Component body=Component.empty()
            .append(Component.literal("CLICK HERE").withStyle(ChatFormatting.BOLD))
            .append(Component.literal(" to grab x"+amount+" "+name+" from sacks!").withStyle(style->style.withBold(false)))
            .withStyle(style->style.withColor(ChatFormatting.YELLOW)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to get from sacks!"))));
        var player=Minecraft.getInstance().player;
        player.sendSystemMessage(Component.literal(" ").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(ChatMessages.prefix().append(body));
        player.sendSystemMessage(Component.literal(" ").withStyle(ChatFormatting.GOLD));
    }

}
