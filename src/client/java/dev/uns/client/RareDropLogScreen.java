package dev.uns.client;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class RareDropLogScreen extends Screen {
    private final Screen previous;
    private EditBox search;
    private int scroll,left,top,panelW,panelH;
    RareDropLogScreen(Screen previous) {super(Component.literal("Rare-drop Collection Log"));this.previous=previous;}
    @Override public boolean isPauseScreen() {return false;}
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta) {}
    @Override protected void init() {
        panelW=Math.max(180,Math.min(620,width-16));panelH=Math.max(120,Math.min(400,height-16));left=(width-panelW)/2;top=(height-panelH)/2;
        search=new EditBox(font,left+10,top+28,panelW-20,20,Component.literal("Search drops"));search.setHint(Component.literal("Search items..."));search.setResponder(text->scroll=0);addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Back"),button->onClose()).bounds(left+10,top+panelH-26,70,20).build());
    }
    @Override public void onClose() {net.minecraft.client.Minecraft.getInstance().gui.setScreen(previous);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {scroll=Math.max(0,scroll-(int)Math.signum(vertical));return true;}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        HudStyle.use(RareDropLog.MODULE);Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        HudStyle.graphicsFrame(g,left,top,panelW,panelH);
        HudFont.draw(g,font,HudFont.fit("RARE-DROP COLLECTION LOG",panelW-20),left+10,top+10,Ui.ACCENT,false);
        String query=search.getValue().toLowerCase(Locale.ROOT);
        var data=RareDropLog.entries().stream().filter(entry->entry.name().toLowerCase(Locale.ROOT).contains(query)).toList();
        int rows=Math.max(1,(panelH-90)/38);scroll=Math.clamp(scroll,0,Math.max(0,data.size()-rows));
        for(int i=scroll;i<Math.min(data.size(),scroll+rows);i++) {
            var entry=data.get(i);int y=top+56+(i-scroll)*38;
            String date=DateTimeFormatter.ofPattern("MMM d, HH:mm:ss").format(Instant.ofEpochMilli(entry.time()).atZone(ZoneId.systemDefault()));
            var stack=entry.id()==null || entry.id().isBlank()?net.minecraft.world.item.ItemStack.EMPTY:tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(entry.id());
            Component name=stack.isEmpty()?Component.literal(entry.name()):stack.getHoverName();
            Component shown=Component.literal(entry.amount()+"x ").append(name);
            if(font.width(HudFont.styled(shown))>panelW-24) shown=HudFont.fit(shown.getString(),panelW-24);
            HudFont.draw(g,font,HudFont.styled(shown),left+12,y,Ui.TEXT,false);
            HudFont.draw(g,font,HudFont.fit(date+" · "+entry.source(),panelW-24),left+12,y+12,Ui.MUTED,false);
            HudFont.draw(g,font,HudFont.text(RareDropTitle.priceCaption(entry.value())),left+12,y+24,entry.value()==null?Ui.MUTED:HudStyle.GOLD,false);
        }
        if(data.isEmpty()) HudFont.draw(g,font,HudFont.fit(RareDropLog.enabled()?"No recorded drops match this search.":"Logging is off. Enable Rare-drop Collection Log in General.",panelW-24),left+12,top+60,Ui.MUTED,false);
        HudFont.draw(g,font,HudFont.text(data.size()+" drops · Scroll to browse"),left+90,top+panelH-20,Ui.MUTED,false);
        super.extractRenderState(g,mx,my,delta);
    }
}
