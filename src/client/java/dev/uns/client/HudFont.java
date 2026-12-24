package dev.uns.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** HUD text is measured and drawn by the same Minecraft renderer, including in previews. */
final class HudFont {
    private static final Style REGULAR = face("hud");
    private static final Style BOLD = face("hud_bold");
    private static final Style REGULAR_SHARP = face("hud_sharp");
    private static final Style BOLD_SHARP = face("hud_bold_sharp");
    private static final Style VANILLA_BOLD = Style.EMPTY.withBold(true);

    private static Style face(String name) {
        return Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("uns", name)));
    }

    static int selection() {
        return HudStyle.design()==0?UnsClient.STATS.option("hudFont", 1, 2):1;
    }

    static Component text(String value) {
        return Component.literal(value).setStyle(selection() == 0 ? REGULAR : Style.EMPTY);
    }

    static Component bold(String value) {
        return Component.literal(value).setStyle(selection() == 0 ? BOLD : VANILLA_BOLD);
    }

    static Component styled(Component value) {
        // Let colored spans inherit the face and preserve explicitly styled game icons.
        return selection() == 0 ? Component.empty().setStyle(REGULAR).append(value) : value;
    }

    static Component fit(String value, int width) {
        var font = Minecraft.getInstance().font;
        Component label = text(value);
        if (font.width(label) <= width) return label;
        int available = width - font.width(text("…"));
        if (available < 0) return Component.empty();
        return text(font.getSplitter().plainHeadByWidth(value, available, label.getStyle()) + "…");
    }

    static void center(GuiGraphicsExtractor g, Component label, int center, int y, int color, boolean shadow) {
        var font = Minecraft.getInstance().font;
        draw(g,font,label,center - font.width(label) / 2,y,color,shadow);
    }

    static void draw(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,Component label,
                     int x,int y,int color,boolean shadow) {
        color=HudStyle.textColor(color);
        if(selection()!=0) {g.text(font,label,x,y,color,shadow);return;}
        var sharp=Component.empty();
        label.visit((style,part)->{
            var face=style.getFont();
            if(face.equals(REGULAR.getFont())) style=style.withFont((style.isBold() ? BOLD_SHARP : REGULAR_SHARP).getFont());
            else if(face.equals(BOLD.getFont())) style=style.withFont(BOLD_SHARP.getFont());
            sharp.append(Component.literal(part).setStyle(style));
            return java.util.Optional.empty();
        },Style.EMPTY);
        int originalWidth=font.width(label),sharpWidth=font.width(sharp);
        if(sharpWidth==0 || originalWidth==0) return;
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(x,y+4.666667f);
        pose.scale(originalWidth/(float)sharpWidth,1f/3f);
        g.text(font,sharp,0,0,color,shadow);
        pose.popMatrix();
    }

    static void draw(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,String label,
                     int x,int y,int color,boolean shadow) {
        g.text(font,label,x,y,HudStyle.textColor(color),shadow);
    }

    private HudFont() {}
}
