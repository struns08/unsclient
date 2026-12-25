package dev.uns.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import dev.uns.client.mixin.InventoryScreenAccessor;
import dev.uns.client.mixin.ScreenWidgetAccessor;

/** Native inventory shortcut positioned relative to the recipe-book toggle. */
final class InventoryTerminalButton {
    private static final class TerminalButton extends AbstractWidget {
        private final Runnable action;
        TerminalButton(Runnable action) {
            super(0,0,22,18,Component.literal("Open ME Terminal"));this.action=action;
            setTooltip(Tooltip.create(Component.literal("Open ME Terminal")));
        }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
            Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
            int x=getX(),y=getY(),accent=Ui.ACCENT;
            boolean hover=isHoveredOrFocused();
            HudStyle.graphicsFrame(g,x,y,width,height,HudStyle.designFor(37),1);
            if(hover) {
                g.fill(x+1,y+1,x+width-1,y+height-1,Ui.alpha(accent,.19f));
                g.fill(x,y,x+width,y+1,accent);g.fill(x,y+height-1,x+width,y+height,accent);
                g.fill(x,y,x+1,y+height,accent);g.fill(x+width-1,y,x+width,y+height,accent);
            }
            // Crisp storage-chest glyph, drawn directly at GUI resolution.
            int ix=x+5,iy=y+4;
            g.fill(ix,iy,ix+12,iy+10,Ui.alpha(accent,hover?.35f:.18f));
            g.fill(ix,iy,ix+12,iy+1,accent);g.fill(ix,iy+9,ix+12,iy+10,accent);
            g.fill(ix,iy,ix+1,iy+10,accent);g.fill(ix+11,iy,ix+12,iy+10,accent);
            g.fill(ix,iy+3,ix+12,iy+4,accent);
            g.fill(ix+5,iy+3,ix+7,iy+6,accent);
        }
        @Override public void onClick(MouseButtonEvent event,boolean doubleClick) {action.run();}
        @Override public boolean keyPressed(KeyEvent event) {
            if(isFocused() && (event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN
                    || event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_SPACE)) {action.run();return true;}
            return super.keyPressed(event);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) {defaultButtonNarrationText(output);}
    }
    static void init() {
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof InventoryScreen)) return;
            var button=new TerminalButton(()->{
                if(enabled() && SkyblockContext.onSkyblock(client)) client.gui.setScreen(new ItemSearchScreen(screen));
            });
            ((ScreenWidgetAccessor)screen).uns$addRenderableWidget(button);
            Runnable update=()->{
                var position=((InventoryScreenAccessor)screen).uns$recipeBookButtonPosition();
                button.setX(position.x()+24);button.setY(position.y());
                button.visible=button.active=enabled() && SkyblockContext.onSkyblock(client);
            };
            update.run();
            ScreenEvents.beforeExtract(screen).register((s,g,mx,my,delta)->update.run());
        });
    }
    private static boolean enabled() {
        return UnsClient.STATS.flag("itemSearch",true) && UnsClient.STATS.flag("itemSearchInventoryButton",true);
    }
    private InventoryTerminalButton() {}
}
