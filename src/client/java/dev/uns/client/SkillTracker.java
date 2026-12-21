package dev.uns.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** Tracks skill gains visible in Hypixel's action bar on this client. */
final class SkillTracker {
    static final List<String> SKILLS=List.of("Combat","Mining","Farming","Foraging","Fishing",
        "Enchanting","Alchemy","Taming","Carpentry","Catacombs","Runecraft","Social","Hunting");
    private static final String NUM="[\\d,]+(?:\\.\\d+)?[kKmMbB]?";
    private static final Pattern GAIN=Pattern.compile("\\+("+NUM+")\\s+("+
        String.join("|",SKILLS)+"|Runecrafting)\\b(?:\\s*\\(\\s*("+NUM+")\\s*/\\s*("+NUM+"))?",Pattern.CASE_INSENSITIVE);
    private static final Pattern DEBUG_CANDIDATE=Pattern.compile("(?i)\\b(?:xp|experience|pickobulus|"+
        String.join("|",SKILLS)+"|Runecrafting)\\b");
    private static final int DEBUG_LIMIT=256;
    private static final Path DEBUG_FILE=net.fabricmc.loader.api.FabricLoader.getInstance()
        .getConfigDir().resolve("uns-xp-debug.log");
    private static final org.slf4j.Logger LOGGER=org.slf4j.LoggerFactory.getLogger("Uns");
    private static final Deque<String> debugHistory=new ArrayDeque<>();
    private record Seen(double amount,Double progress,Double nextLevel,String message,long time) {}
    private static final Map<String,Seen> recent=new HashMap<>();
    private static final Map<String,Double> session=new HashMap<>();
    private static boolean dirty,debugDirty;
    private static long lastSave,lastDebugSave;
    static long revision;
    private static double number(String raw) {
        if(raw==null) return 0;
        String s=raw.replace(",","").toLowerCase(Locale.ROOT);
        double multiplier=1;
        if(s.endsWith("k") || s.endsWith("m") || s.endsWith("b")) {
            multiplier=s.endsWith("k")?1e3:s.endsWith("m")?1e6:1e9;
            s=s.substring(0,s.length()-1);
        }
        try {return Double.parseDouble(s)*multiplier;} catch(NumberFormatException e) {return 0;}
    }
    static void actionBar(String message) {
        String clean=message.replaceAll("§.","").replaceAll("[\\r\\n]+"," ").strip();
        if(!DEBUG_CANDIDATE.matcher(clean).find()) return;
        if(!SkyblockContext.onSkyblock(Minecraft.getInstance())) {
            captureDebug(clean,"ignored: not on SkyBlock",System.currentTimeMillis());
            return;
        }
        var match=GAIN.matcher(clean);
        long now=System.currentTimeMillis();
        List<String> details=new ArrayList<>();
        while(match.find()) {
            String raw=match.group(2);
            String skill=raw.equalsIgnoreCase("Runecrafting")?"Runecraft":
                SKILLS.stream().filter(s->s.equalsIgnoreCase(raw)).findFirst().orElse(null);
            double amount=number(match.group(1));
            if(skill==null || amount<=0 || !Double.isFinite(amount)) {
                details.add("rejected gain="+match.group(1));
                continue;
            }
            Double progress=match.group(3)==null?null:number(match.group(3));
            Double nextLevel=match.group(4)==null?null:number(match.group(4));
            Seen old=recent.get(skill);
            double gain=amount;
            boolean duplicate=false;
            Double delta=null;
            if(progress!=null && Double.isFinite(progress)) {
                if(old!=null && old.progress()!=null) {
                    double progressDelta=progress-old.progress();
                    if(progressDelta<0 && old.nextLevel()!=null && old.nextLevel()>old.progress())
                        progressDelta+=old.nextLevel();
                    if(progressDelta>0 && Double.isFinite(progressDelta)) gain=Math.max(amount,progressDelta);
                    else if(progressDelta==0 && old.amount()==amount && old.message().equals(clean)
                        && now-old.time()<100) duplicate=true;
                    delta=progressDelta;
                }
            } else if(old!=null && now-old.time()<100 && old.amount()==amount && old.message().equals(clean)) {
                duplicate=true;
            }
            recent.put(skill,new Seen(amount,progress,nextLevel,clean,now));
            details.add("skill="+skill+" announced="+amount+" progress="+progress+" next="+nextLevel+
                " delta="+delta+" counted="+(duplicate?0:gain)+" duplicate="+duplicate);
            if(!duplicate) {
                session.merge(skill,gain,Double::sum);
                UnsClient.STATS.addSkillXp(LocalDate.now(),skill,gain);
                revision++;
                dirty=true;
            }
        }
        captureDebug(clean,details.isEmpty()?"NO_SKILL_GAIN_MATCH":String.join("; ",details),now);
    }
    static void tick() {
        long now=System.currentTimeMillis();
        if(dirty && now-lastSave>=10000) {
            UnsClient.STATS.save();dirty=false;lastSave=now;
        }
        if(debugDirty && now-lastDebugSave>=2000) saveDebug();
    }
    private static synchronized void captureDebug(String message,String result,long now) {
        String line=now+" | "+message+" | "+result;
        if(line.length()>1200) line=line.substring(0,1200);
        if(debugHistory.size()==DEBUG_LIMIT) debugHistory.removeFirst();
        debugHistory.addLast(line);
        debugDirty=true;
    }
    static synchronized void saveDebug() {
        if(!debugDirty) return;
        Path temp=DEBUG_FILE.resolveSibling(DEBUG_FILE.getFileName()+".tmp");
        try {
            Files.createDirectories(DEBUG_FILE.getParent());
            Files.write(temp,List.copyOf(debugHistory),StandardCharsets.UTF_8);
            try {Files.move(temp,DEBUG_FILE,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex) {Files.move(temp,DEBUG_FILE,StandardCopyOption.REPLACE_EXISTING);}
            debugDirty=false;lastDebugSave=System.currentTimeMillis();
        } catch(IOException ex) {
            LOGGER.warn("Could not save XP action-bar diagnostic log to {}",DEBUG_FILE,ex);
        }
    }
    static double xp(String skill,int period) {
        if(period==0) return session.getOrDefault(skill,0d);
        if(period==4) return UnsClient.STATS.allSkillXp(skill);
        int days=period==1?1:period==2?7:30;
        double total=0;
        for(int i=0;i<days;i++) total+=UnsClient.STATS.skillXp(LocalDate.now().minusDays(i),skill);
        return total;
    }
    static double total(int period) {
        return SKILLS.stream().mapToDouble(s->xp(s,period)).sum();
    }
    static String format(double xp) {
        return String.format(Locale.US,xp<100 && xp%1!=0?"%,.1f":"%,.0f",xp);
    }
    private SkillTracker() {}
}
