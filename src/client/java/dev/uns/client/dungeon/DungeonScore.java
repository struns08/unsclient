package dev.uns.client.dungeon;

import java.util.regex.Pattern;

/** Server scoreboard and tab snapshots. The score projects entry into Blood and the boss. */
public final class DungeonScore {
    private static final int[] REQUIRED={30,30,40,50,60,70,85,100};
    private static final int[] SECONDS={1200,600,600,600,720,600,720,840};
    private static final Pattern STAT=Pattern.compile("(Cleared|Secrets Found|Completed Rooms|Crypts|Deaths):\\s*(\\d{1,4}(?:\\.\\d{1,3})?)(%?)");
    private static final Pattern PUZZLE=Pattern.compile(".+?: \\[([✖✦✔])]($| .*)");
    private static final Pattern TIME=Pattern.compile("Time Elapsed:\\s*(?:(\\d{1,2})h *)?(?:(\\d{1,2})m *)?(\\d{1,2})s");
    public int rooms,cleared,crypts,deaths,unsolved,secrets,seconds;
    public double percent;
    public boolean blood,boss,spirit,paul,prince,bat,mimic;
    public void read(Iterable<String> board,Iterable<String> tab) {
        int pending=0;
        for(var line:board) {
            stat(line);
            var m=TIME.matcher(line);
            if(m.find()) seconds=(m.group(1)==null?0:Integer.parseInt(m.group(1))*3600)
                +(m.group(2)==null?0:Integer.parseInt(m.group(2))*60)+Integer.parseInt(m.group(3));
        }
        boolean puzzles=false;
        for(var line:tab) {
            stat(line);
            var m=PUZZLE.matcher(line.strip());
            if(m.matches()) {puzzles=true;if(!m.group(1).equals("✔")) pending++;}
        }
        if(puzzles) unsolved=pending;
    }
    private void stat(String line) {
        var m=STAT.matcher(line);
        if(!m.find()) return;
        double n=Double.parseDouble(m.group(2));
        switch(m.group(1)) {
            case "Cleared" -> cleared=(int)n;
            case "Secrets Found" -> {if(m.group(3).isEmpty()) secrets=(int)n;else percent=n;}
            case "Completed Rooms" -> rooms=(int)n;
            case "Crypts" -> crypts=(int)n;
            case "Deaths" -> deaths=Math.max(deaths,(int)n);
        }
    }
    public static int speed(double overtime) {
        if(overtime<=0) return 100;
        double loss=overtime<20?overtime/2.0:overtime<40?10+(overtime-20)/4.0:
            overtime<50?15+(overtime-40)/5.0:overtime<60?17+(overtime-50)/6.0:
            18+2.0/3+(overtime-60)/7.0;
        return Math.max(0,100-(int)loss);
    }
    public int totalRooms() {return cleared==0?0:(int)Math.round(rooms*100.0/cleared);}
    public int totalSecrets() {return percent==0?0:(int)Math.round(secrets*100/percent);}
    public int score(String floor) {return score(floor,percent);}
    private int score(String floor,double pct) {
        if(totalRooms()==0 || !floor.matches("E|[FM][1-7]")) return -1;
        boolean master=floor.startsWith("M"),entry=floor.equals("E");
        int f=entry?0:floor.charAt(1)-'0';
        int projected=Math.min(totalRooms(),rooms+(boss?0:(blood?0:1)+(entry?0:1)));
        int skill=20+Math.max(0,80*projected/totalRooms()-10*unsolved-deathPenalty());
        int explore=60*projected/totalRooms()+Math.min(40,(int)(40*pct/(master?100:REQUIRED[f])));
        int limit=master && f<7?(f==6?600:480):SECONDS[f];
        int speed=speed(100.0*(seconds-limit)/limit);
        int bonus=Math.min(crypts,5)+(f>=6 && (mimic || percent>=100)?2:0)+(prince?1:0)+(bat?1:0)+(paul?10:0);
        return entry?Math.round(skill*.7f)+Math.round(explore*.7f)+Math.round(speed*.7f)+Math.round(bonus*.7f):
            skill+explore+speed+bonus;
    }
    public int deathPenalty() {return 2*deaths-(deaths>0 && spirit?1:0);}
    /** Minimum total for a full clear within the speed limit, given bonuses already earned. */
    public int minimum(String floor,int total) {
        if(total<=0 || !floor.matches("[FM][1-7]")) return -1;
        int f=floor.charAt(1)-'0';
        int points=40+deathPenalty()-Math.min(crypts,5)-(mimic && f>=6?2:0)-(paul?10:0)-(prince?1:0)-(bat?1:0);
        if(points>40) return -1;
        int required=floor.startsWith("M")?100:REQUIRED[f];
        return (total*required*points+3999)/4000;
    }
    public int needed(String floor,int target) {
        if(score(floor)>=target) return 0;
        int total=totalSecrets();
        if(total==0 || total>200 || score(floor,100)<target) return -1;
        for(int i=secrets+1;i<=total;i++) if(score(floor,i*100.0/total)>=target) return i-secrets;
        return -1;
    }
}
