package dev.uns.client;

import java.util.function.IntPredicate;

/** Keep dashboard labels readable when the bundled font has no glyph for a symbol. */
final class UiText {
    static String readable(String text,IntPredicate supported) {
        StringBuilder out=null;
        for(int i=0;i<text.length();) {
            int at=i,cp=text.codePointAt(i);i+=Character.charCount(cp);
            if(supported.test(cp)) {if(out!=null)out.appendCodePoint(cp);continue;}
            if(out==null)out=new StringBuilder(text.length()+8).append(text,0,at);
            out.append(switch(cp) {
                case 0x2010,0x2011,0x2012,0x2013,0x2014,0x2212 -> "-";
                case 0x2192,0x21d2 -> "->";
                case 0x2190,0x21d0 -> "<-";
                case 0x2194,0x21d4 -> "<->";
                case 0x2191 -> "^";
                case 0x2193 -> "v";
                case 0x2026 -> "...";
                case 0x2018,0x2019,0x2032 -> "'";
                case 0x201c,0x201d,0x2033 -> "\"";
                case 0x00a0,0x2007,0x202f -> " ";
                case 0x00b7,0x2022 -> " / ";
                case 0x00d7 -> "x";
                case 0x00b0 -> " deg";
                case 0x2044,0x2215 -> "/";
                case 0x2264 -> "<=";
                case 0x2265 -> ">=";
                case 0x2713,0x2714 -> "+";
                case 0x2717,0x2718,0x2716 -> "x";
                case 0x26a0 -> "!";
                default -> "?";
            });
        }
        return out==null?text:out.toString();
    }
    private UiText() {}
}
