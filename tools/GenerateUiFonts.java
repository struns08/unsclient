import java.awt.*;
import java.awt.font.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;

// Offline asset generator. The mod itself does not initialize AWT.
public class GenerateUiFonts {
    public static void main(String[] args) throws Exception {
        Path dir=Path.of("src/main/resources/assets/uns/fonts");
        for(String name:new String[]{"SpaceGrotesk-Medium","SpaceGrotesk-Bold"}) {
            Font font=Font.createFont(Font.TRUETYPE_FONT,dir.resolve(name+".ttf").toFile()).deriveFont(48f);
            FontRenderContext frc=new FontRenderContext(null,true,true);
            try(var out=new DataOutputStream(Files.newOutputStream(dir.resolve(name+".glyphs")))) {
                out.writeInt(0x554e5346);
                out.writeFloat(font.getLineMetrics("Ag",frc).getAscent());
                out.writeInt(224);
                for(int cp=32;cp<=255;cp++) {
                    String s=String.valueOf((char)cp);
                    GlyphVector glyph=font.createGlyphVector(frc,s);
                    Rectangle bounds=glyph.getPixelBounds(frc,0,0);
                    int w=Math.max(1,bounds.width), h=Math.max(1,bounds.height);
                    BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g=img.createGraphics();
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                    g.setColor(Color.WHITE);
                    g.drawGlyphVector(glyph,-bounds.x,-bounds.y);
                    g.dispose();
                    out.writeInt(cp); out.writeFloat((float)glyph.getGlyphPosition(1).getX());
                    out.writeInt(bounds.x); out.writeInt(bounds.y); out.writeInt(w); out.writeInt(h);
                    for(int y=0;y<h;y++) for(int x=0;x<w;x++) out.writeByte(img.getRGB(x,y)>>>24);
                }
            }
        }
    }
}
