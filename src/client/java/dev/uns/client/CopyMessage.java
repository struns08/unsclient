package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.mixin.ChatComponentAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Copy the original chat component, including portions wrapped off the screen. */
final class CopyMessage {
    private long copiedUntil;

    static void install(Screen screen) {
        if(!(screen instanceof ChatScreen)) return;
        var copy=new CopyMessage();
        ScreenMouseEvents.allowMouseClick(screen).register(copy::allowClick);
        ScreenEvents.afterExtract(screen).register((s,g,mx,my,delta)->{
            if(copy.copiedUntil==0 || System.nanoTime()>=copy.copiedUntil) return;
            var font=Minecraft.getInstance().font;
            String label="Message copied";
            g.text(font,label,s.width-font.width(label)-6,s.height-29,0xff99edbe,true);
        });
    }

    private boolean allowClick(Screen screen,MouseButtonEvent event) {
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT || !event.hasControlDown()
                || !UnsClient.STATS.flag("copyMessage",true)) return true;
        var client=Minecraft.getInstance();
        var chat=client.gui.hud.getChat();
        var access=(ChatComponentAccessor)chat;
        // Match the focused chat renderer's scaled origin, bottom margin and line spacing.
        float scale=client.options.chatScale().get().floatValue();
        if(scale<=0) return true;
        int bottom=(int)Math.floor((screen.height-40)/scale);
        double x=event.x()/scale-4;
        int fromBottom=bottom-1-(int)Math.floor(event.y()/scale);
        if(x<0 || fromBottom<0) return true;
        int row=fromBottom/access.uns$lineHeight();
        int index=access.uns$scroll()+row;
        var lines=access.uns$lines();
        if(row>=chat.getLinesPerPage() || index<0 || index>=lines.size()) return true;
        var line=lines.get(index);
        if(x>=client.font.width(line.content())) return true;
        String text=line.parent().content().getString().replaceAll("(?i)§[0-9a-fk-orx]","");
        if(text.isBlank()) return true;
        client.keyboardHandler.setClipboard(text);
        copiedUntil=System.nanoTime()+1_200_000_000L;
        return false; // Don't also activate a link, command or insertion.
    }
}
