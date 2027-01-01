package dev.uns.client;

import java.util.*;
import java.util.function.IntPredicate;

public final class UiTextVerification {
    private static int checks;
    private static void check(boolean b,String name){checks++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        IntPredicate ascii=c->c>=32&&c<127;
        check(UiText.readable("Range 25–500",ascii).equals("Range 25-500"),"ranges use a dash, not a question mark");
        check(UiText.readable("Options → Controls → Keys",ascii).equals("Options -> Controls -> Keys"),"paths use readable arrows");
        check(UiText.readable("Remove profile?",ascii).equals("Remove profile?"),"genuine questions retained");
        check(UiText.readable("1 / 4",ascii).equals("1 / 4"),"existing slash unchanged");
        check(UiText.readable("Left ↔ Right",ascii).equals("Left <-> Right"),"bidirectional arrow");
        check(UiText.readable("Wait…",ascii).equals("Wait..."),"ellipsis");
        check(UiText.readable("−1 ≤ 0 ≥ −2",ascii).equals("-1 <= 0 >= -2"),"math symbols");
        check(UiText.readable("A → B",c->true).equals("A → B"),"supported glyph is preserved");
        var canvas=new SmoothCanvas();
        for(boolean bold:new boolean[]{false,true})for(float size:new float[]{11,14,18}) {
            check(canvas.textWidth("Range 25–500",size,bold)==canvas.textWidth("Range 25-500",size,bold),"real atlas measures range fallback consistently");
            check(canvas.textWidth("Options → Controls",size,bold)==canvas.textWidth("Options -> Controls",size,bold),"real atlas measures arrow fallback consistently");
            int[] a=new int[640*60],b=new int[640*60];
            canvas.begin(a,640,60,1);canvas.text("Range 25–500  Options → Controls",2,2,size,0xffffffff,bold);canvas.end();
            canvas.begin(b,640,60,1);canvas.text("Range 25-500  Options -> Controls",2,2,size,0xffffffff,bold);canvas.end();
            check(Arrays.equals(a,b),"actual raster uses same glyphs as measurement");
        }
        System.out.println("UI symbol fallbacks: "+checks+" checks passed.");
    }
}
