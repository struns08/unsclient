package dev.uns.client;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.profile.items.storage.StorageAPI;

/** Draws already-synced storage contents beside the normal item tooltip. */
public final class StoragePreview {
    private StoragePreview() {}

    public static void draw(GuiGraphicsExtractor g,AbstractContainerScreen<?> screen,Slot slot,int mouseX,int mouseY) {
        var client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("storagePreview",false) || !UnsClient.STATS.flag("storageContentPreview",true)
                || !SkyblockContext.onSkyblock(client) || StorageRenamer.editing(screen)
                || slot==null || !slot.hasItem()
                || !screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("storage")) return;
        var identity=StorageNameRules.entry(slot.getItem().getHoverName().getString());
        if(identity==null) return;
        int index=identity.number()-1;
        boolean rift=tech.thatgravyboat.skyblockapi.api.location.LocationAPI.INSTANCE.getIsland()
            ==tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland.THE_RIFT;
        var pages=identity.kind()==StorageNameRules.Kind.BACKPACK?StorageAPI.INSTANCE.getBackpacks()
            :rift?StorageAPI.INSTANCE.getRiftStorage():StorageAPI.INSTANCE.getEnderchests();
        var page=pages.stream().filter(p->p.getIndex()==index).findFirst().orElse(null);
        if(page==null) return;
        var items=page.getItems();
        int rows=Math.max(1,Math.min(6,(items.size()+8)/9));
        int w=172,h=25+rows*18;
        float scale=Math.min(1f,Math.min((g.guiWidth()-12f)/w,(g.guiHeight()-12f)/h));
        int scaledW=Math.round(w*scale),scaledH=Math.round(h*scale);
        int x=mouseX-scaledW-14;
        if(x<6) x=Math.min(g.guiWidth()-scaledW-6,mouseX+14);
        x=Math.max(6,x);
        int y=Math.clamp(mouseY-scaledH/2,6,Math.max(6,g.guiHeight()-scaledH-6));
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        var pose=g.pose();pose.pushMatrix();pose.translate(x,y);pose.scale(scale,scale);
        g.fill(0,0,w,h,0xf20c1019);g.fill(0,0,w,2,Ui.ACCENT);
        String heading=StorageRenamer.previewName(identity);
        g.text(client.font,client.font.plainSubstrByWidth(heading,w-14),7,8,Ui.ACCENT,false);
        for(int i=0;i<rows*9;i++) {
            int px=5+(i%9)*18,py=22+(i/9)*18;
            g.fill(px,py,px+17,py+17,0xff242332);
            if(i>=items.size()) continue;
            ItemStack stack=items.get(i);
            if(stack==null || stack.isEmpty()) continue;
            g.item(stack,px,py);
            g.itemDecorations(client.font,stack,px,py);
        }
        pose.popMatrix();
    }
}
