package dev.uns.client;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;

/** Sweep thresholds and 26-neighbor traversal adapted from Skyblocker's
 * SweepOverlay (LGPL-3.0). See THIRD_PARTY_NOTICES.md. */
final class SweepPreviewRules {
    enum Wood { BASIC, FIG, MANGROVE, HELIX }
    private static final int[] FIG={7,9,11,16,21,26,34,42,50,62,74,86,102,118,134,154,174,194,214,234};
    private static final int[] MANGROVE={50,55,60,75,90,105,130,155,180,230,280,330,405,480,555,655,755,855,955,1055};
    private static final int[] HELIX={150,160,170,200,230,260,320,380,440,540,640,740,890,1040,1190,1390,1590,1790,1990,2190};
    private static final Pattern STAT=Pattern.compile("(?i)(?<![\\p{L}])Sweep:\\s*[^\\d\\-]*([\\d,]+(?:\\.\\d+)?)");
    static double stat(List<String> lines) {
        for(String line:lines) {
            var match=STAT.matcher(line.replaceAll("§.","").replace('\u00a0',' '));
            if(match.find()) try {
                double value=Double.parseDouble(match.group(1).replace(",",""));
                if(Double.isFinite(value) && value>=0) return value;
            } catch(NumberFormatException ignored) {}
        }
        return -1;
    }
    static int limit(double sweep,Wood wood) {
        if(!Double.isFinite(sweep) || sweep<=0) return 0;
        if(wood==Wood.BASIC) return (int)Math.min(1+sweep,36);
        int count=0;
        for(int required:switch(wood) {case FIG->FIG;case MANGROVE->MANGROVE;case HELIX->HELIX;default->throw new IllegalArgumentException();}) {
            if(sweep<required) break;
            count++;
        }
        return count;
    }
    static List<BlockPos> connected(BlockPos target,int cap,Predicate<BlockPos> matches) {
        if(cap<=0 || !matches.test(target)) return List.of();
        cap=Math.min(cap,36);
        var queue=new ArrayDeque<BlockPos>();var visited=new HashSet<BlockPos>();var result=new ArrayList<BlockPos>();
        target=target.immutable();queue.add(target);visited.add(target);
        while(!queue.isEmpty() && result.size()<cap) {
            BlockPos pos=queue.removeFirst();
            if(!matches.test(pos)) continue;
            result.add(pos);
            if(result.size()==cap) break;
            for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++) for(int z=-1;z<=1;z++) {
                if(x==0 && y==0 && z==0) continue;
                BlockPos neighbor=pos.offset(x,y,z);
                if(visited.add(neighbor) && matches.test(neighbor)) queue.addLast(neighbor);
            }
        }
        return List.copyOf(result);
    }
    private SweepPreviewRules() {}
}
