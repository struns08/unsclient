package dev.uns.client;

import java.text.Normalizer;
import java.util.Optional;
import java.util.regex.Pattern;

final class ChatWaypointRules {
    record Coordinates(int x,int y,int z) {String label() {return x+", "+y+", "+z;}}
    record Point(float x,float y) {}
    private static final String NUMBER="(-?\\d{1,8}(?:\\.\\d{1,3})?)";
    private static final Pattern LABELED=Pattern.compile("(?i)(?<![\\p{L}\\p{N}_])x\\s*[:=]\\s*"+NUMBER+"\\s*[,;]?\\s*y\\s*[:=]\\s*"+NUMBER+"\\s*[,;]?\\s*z\\s*[:=]\\s*"+NUMBER+"(?![\\p{L}\\p{N}_.])");
    private static final Pattern TRIPLE=Pattern.compile("(?<![\\p{L}\\p{N}_.])"+NUMBER+"(?:\\s*,\\s*|\\s+)"+NUMBER+"(?:\\s*,\\s*|\\s+)"+NUMBER+"(?![\\p{L}\\p{N}_.])");
    private static final Pattern GROUPED_AMOUNT=Pattern.compile("[+-]?\\d{1,3}(?:,\\d{3}){2,}(?:\\.\\d+)?");
    private static final Pattern COORDINATE_HINT=Pattern.compile("(?i)\\b(?:coords?|coordinates?|waypoints?|location|loc)\\b");
    private static final Pattern TRANSACTION=Pattern.compile("(?is)\\b(?:you\\s+(?:sold|bought|purchased|paid|earned|received|withdrew|deposited)|(?:bazaar|auction)\\s+(?:order|sale|purchase|bid|claim)|(?:sell|buy)\\s+order|(?:sold|bought|selling|purchased)\\b.*\\b(?:for|to)|(?:transaction|sale)\\s+(?:completed|complete))\\b");
    static Optional<Coordinates> parse(String text) {
        String plain=Normalizer.normalize(text.replaceAll("§.",""),Normalizer.Form.NFKC).replace('\u2212','-');
        for(Pattern pattern:new Pattern[]{LABELED,TRIPLE}) {
            var match=pattern.matcher(plain);
            while(match.find()) {
                if(pattern==TRIPLE) {
                    String before=plain.substring(Math.max(0,match.start()-64),match.start());
                    String after=plain.substring(match.end());
                    boolean coordinateHint=COORDINATE_HINT.matcher(before).find();
                    // A price such as 1,234,567 is one number, not X=1 Y=234 Z=567.
                    // Compact all-positive triples with that shape need explicit coordinate context.
                    if(GROUPED_AMOUNT.matcher(match.group()).matches() && !coordinateHint) continue;
                    // Never carve a triple out of a larger comma-grouped number / number list.
                    if(before.matches("(?s).*\\d\\s*,\\s*$") || after.matches("(?s)^\\s*,\\s*[+-]?\\d.*")) continue;
                    if(TRANSACTION.matcher(plain).find() && !coordinateHint) continue;
                    if(before.matches("(?is).*(?:coins?|purse|profit|price|cost|balance|bank)\\s*:?\\s*$")
                        || after.matches("(?is)^\\s*(?:coins?|bits)\\b.*")) continue;
                }
                double x=Double.parseDouble(match.group(1)),y=Double.parseDouble(match.group(2)),z=Double.parseDouble(match.group(3));
                if(Math.abs(x)>29999984 || Math.abs(z)>29999984 || y< -2048 || y>2048) continue;
                return Optional.of(new Coordinates((int)Math.floor(x),(int)Math.floor(y),(int)Math.floor(z)));
            }
        }
        return Optional.empty();
    }
    /** Keep a waypoint on the edge of the viewport when it is behind/offscreen. */
    static Point anchor(int width,int height,float x,float y,float w) {
        if(!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(w) || width<1 || height<1) return null;
        float cx=width/2f,cy=height/2f,divisor=Math.max(.001f,Math.abs(w));
        float dx=x/divisor*cx,dy=-y/divisor*cy;
        if(w<=.03f && Math.abs(dx)+Math.abs(dy)<.001f) dy=cy;
        float fit=Math.max(Math.abs(dx)/Math.max(1,cx-12),Math.abs(dy)/Math.max(1,cy-18));
        if(fit>1 || w<=.03f && fit>0) {dx/=fit;dy/=fit;}
        return new Point(cx+dx,cy+dy);
    }
    private ChatWaypointRules() {}
}
