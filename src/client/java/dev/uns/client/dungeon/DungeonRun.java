package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import tech.thatgravyboat.skyblockapi.api.data.MayorPerks;

final class DungeonRun {
    static DungeonScore stats=new DungeonScore();
    static boolean boss,terracotta,finished,watcherDone;
    static long started,bloodOpen,move,freeze,creation,bossAt;
    static int score=-1,phase=-1;
    static String encounter="";
    static final Map<String,Long> splits=new LinkedHashMap<>();
    private static boolean gate;
    private static int chatDeaths;
    private static final DungeonRunSignals SIGNALS=new DungeonRunSignals();
    private static final Pattern PUZZLES=Pattern.compile("Puzzles: *[(]([5-9])[)]");
    private static final Set<Integer> sent=new HashSet<>();
    private static final Pattern TERMINAL=Pattern.compile("(\\w+) (?:activated a (terminal|lever)|completed a (device))! \\((\\d)/(\\d)\\)");
    private static final Pattern ENTER=Pattern.compile("(?m)^(?:\\[[^\\n]+?] )?(\\w+) entered (?:MM )?The Catacombs, (?:Floor [IV]+|Entrance)!");
    private static final Pattern BOSS=Pattern.compile("^\\[BOSS] (Maxor|Storm|Goldor|Necron|Wither King|The Wither King|Bonzo|Scarf|The Professor|Thorn|Livid|Sadan): .*");
    record Point(String kind,int phase,String name,int[] pos) {
        BlockPos block() {return new BlockPos(pos[0],pos[1],pos[2]);}
        String nearest(double max) {
            String match="";
            for(var p:API.getTeammates()) {
                var player=p.getRealPlayer();
                if(player==null || p.getDead()) continue;
                double dist=player.blockPosition().distSqr(block());
                if(dist<max) {max=dist;match=p.getName();}
            }
            return match;
        }
    }
    static final Point[] GOLDOR=RoomIndex.json("goldorwaypoints.json",Point[].class);
    static final Map<Point,String> completed=new HashMap<>();
    static void reset() {
        stats=new DungeonScore();chatDeaths=0;
        boss=terracotta=finished=gate=watcherDone=false;
        started=bloodOpen=move=freeze=bossAt=0;
        score=phase=-1;encounter="";
        splits.clear();sent.clear();completed.clear();
        SIGNALS.reset();
        // Instance creation is a cross-world cooldown and survives a transfer to the hub.
    }
    static long now() {return System.currentTimeMillis();}
    static void cooldown() {
        if(creation>0 && now()>=creation) {
            creation=0;
            if(on("creationCooldown") && on("cooldownChat")) local("Dungeon instance ready.");
        }
        if(move>0 && now()>=move) {
            if(on("bloodCampTimer") && !stats.blood) title("Kill Blood");
            move=0;
        }
    }
    static void local(String text) {
        var p=Minecraft.getInstance().player;
        if(p!=null) DungeonChat.add(Component.literal("[UNS] "+text).withColor(0x66ddff));
    }
    static void update(Minecraft mc) {
        if(finished) return;
        var lines=board(mc);
        var list=tab(mc);
        if(started!=0) stats.seconds=Math.max(0,(int)((now()-started)/1000));
        stats.read(lines,list);
        var signals=SIGNALS.update(API.getInBoss(),API.getCompleted(),boss);
        if(on("possibleTrinity") && !sent.contains(-2) && list.stream().anyMatch(line->PUZZLES.matcher(line).find())) {
            sent.add(-2);title("Possible Trinity");
            if(on("trinityParty")) party("Five puzzles · possible Trinity room!");
        }
        if(started==0 && (API.getStarted() || stats.seconds>0)) started=now()-stats.seconds*1000L;
        if(started==0) return;
        if(API.getBloodOpened() && bloodOpen==0) open();
        if(signals.enterBoss()) enterBoss();
        if(signals.complete()) finish();
        stats.paul=MayorPerks.INSTANCE.getEZPZ().getActive();
        stats.boss=boss;
        score=stats.score(floor);
        if(finished || score<0) return;
        for(int target:new int[]{270,300}) if(score>=target && sent.add(target)) {
            if(target==270 && score>=300) continue;
            String key="dungeonScore.enableDungeonScore"+target;
            String message=text("message"+target,target+" Score Reached!").replace("[score]",Integer.toString(target));
            if(on("scoreMilestones")) local(message);
            if(on(key+"Title")) title(message);
            if(on(key+"Sound")) sound("entity.player.levelup",1);
            if(on(key+"Message")) party(message);
        }
        if(score>=100+number("cryptsThreshold",150,201) && stats.crypts<5 && sent.add(-1)
            && on("dungeonScore.enableDungeonCryptsMessage")) party(text("cryptMessage","Missing [missing] crypts!").replace("[missing]",""+(5-stats.crypts)).replace("[crypts]",""+stats.crypts));
    }
    static String objective() {
        if(finished) return "Run complete";
        if(started==0) return "Ready up with Mort";
        if(phase>=0) return "Goldor · Section "+(phase+1);
        if(boss) return encounter.isBlank()?"Defeat the boss":"Defeat "+encounter;
        if(stats.blood) return "Enter the boss room";
        if(bloodOpen!=0) return "Clear the Blood Room";
        if(API.getBloodKeys()>0) return "Open the Blood Door";
        if(API.getWitherKeys()>0) return "Open a Wither Door";
        return "Clear starred mobs";
    }
    private static void split(String name) {if(started!=0) splits.putIfAbsent(name,Math.max(0,now()-started));}
    private static void open() {bloodOpen=now();split("Blood");}
    private static void enterBoss() {
        boss=true;bossAt=now();stats.blood=true;move=0;split("Boss");
    }
    private static void finish() {
        finished=true;terracotta=false;phase=-1;move=freeze=0;split("End");
    }
    static void bonus(String kind,boolean announce) {
        boolean had=switch(kind) {case "Mimic" -> stats.mimic; case "Prince" -> stats.prince; default -> stats.bat;};
        if(had) return;
        switch(kind) {case "Mimic" -> stats.mimic=true;case "Prince" -> stats.prince=true;default -> stats.bat=true;}
        if(announce && on(kind.toLowerCase(Locale.ROOT)+"Message.send"+kind+"Message")) party(text("message"+kind,kind+" dead!"));
    }
    static boolean chat(String s) {
        var entered=ENTER.matcher(s);
        var player=Minecraft.getInstance().player;
        if(entered.find() && player!=null && entered.group(1).equals(player.getGameProfile().name())) creation=now()+30000;
        DungeonParty.chat(s);
        DungeonMenus.chat(s);
        if(!active()) return true;
        SecretCompass.chat(s);
        if(DungeonSecrets.receive(s)) return false;
        if(s.startsWith("Party > ")) {
            for(String k:List.of("Mimic","Prince","Bat")) if(s.endsWith(": "+k+" dead!") || s.endsWith(": "+k+" Killed!") ||
                s.endsWith(": "+k+" dead")) bonus(k,false);
            String payload=s.substring(s.indexOf(':')+1).strip();
            for(String phrase:text("extraMimic","").split(",")) if(!phrase.isBlank() && payload.equalsIgnoreCase(phrase.strip())) bonus("Mimic",false);
            if(s.endsWith("$SKYTILS-DUNGEON-SCORE-MIMIC$")) bonus("Mimic",false);
            return true;
        }
        if(s.equals("A Prince falls. +1 Bonus Score")) bonus("Prince",true);
        if(s.equals("A Bat has been slain. +1 Bonus Score")) bonus("Bat",true);
        if(s.startsWith("This chest is locked") || s.contains("chest is locked!")) DungeonSecrets.locked();
        if(s.startsWith("☠ ") && s.endsWith("became a ghost.")) {
            stats.deaths=Math.max(stats.deaths,++chatDeaths);
            DungeonHistory.death(s.substring(2).split(" ")[0]);
        }
        if(s.contains("Spirit Pet") && (s.contains("death penalty") || s.contains("score penalty"))) stats.spirit=true;
        if(s.startsWith("Dungeon starts in 1 second.") && started==0) started=now()+1000;
        if(s.equals("The BLOOD DOOR has been opened!") || s.startsWith("[BOSS] The Watcher:") && bloodOpen==0) open();
        if(s.equals("[BOSS] The Watcher: Let's see how you can handle this.")) {
            double elapsed=(now()-bloodOpen+100)/1000d;
            if(elapsed>=1 && elapsed<=34) move=bloodOpen+(elapsed>=31?36:elapsed>=28?33:elapsed>=25?30:elapsed>=22?27:24)*1000-150;
        }
        if(s.equals("[BOSS] The Watcher: That will be enough for now.")) watcherDone=true;
        if(s.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) {
            stats.blood=true;move=0;split("Clear");
        }
        var match=BOSS.matcher(s);
        if(match.matches() && !finished) {
            if(!boss) enterBoss();
            String who=match.group(1);
            if(!who.equals(encounter) && !encounter.isBlank()) split(who);
            encounter=who;
            if(who.equals("Sadan")) {
                if(s.contains("So you made it all the way here")) terracotta=true;
                if(s.endsWith("ENOUGH!")) {terracotta=false;split("Giants");}
            }
            if(s.endsWith("Oh? You found my Guardians' one weakness?")) freeze=5700;
        }
        if(floor7()) terminal(s);
        if(DungeonRunSignals.finishMessage(s)) finish();
        if(on("architectNotifier") && player!=null && (s.startsWith("PUZZLE FAIL!") ||
            s.startsWith("[STATUE] Oruo the Omniscient:") && s.contains("chose the wrong"))) {
            title("Puzzle failed!");
            DungeonChat.add(Component.literal(" ").withStyle(ChatFormatting.GOLD));
            DungeonChat.add(Component.empty()
                .append(Component.literal("[UNS] ").withStyle(ChatFormatting.DARK_PURPLE))
                .append(Component.literal("CLICK HERE to grab Architect's First Draft from sacks!").withStyle(ChatFormatting.GOLD))
                .withStyle(style->style.withBold(true).withUnderlined(true)
                    .withClickEvent(new ClickEvent.RunCommand("/gfs ARCHITECT_FIRST_DRAFT 1"))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Get 1 Architect's First Draft from sacks")))));
            DungeonChat.add(Component.literal(" ").withStyle(ChatFormatting.GOLD));
        }
        return !filtered(s);
    }
    static boolean filtered(String s) {
        if(on("filterBoss") && s.startsWith("[BOSS] ") && !s.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) return true;
        if(on("filterKeys") && s.matches("(?:A (?:Wither|Blood) Key was picked up!|[^:]+ has obtained (?:Wither|Blood) Key!|[^:]+ opened a WITHER door!|The BLOOD DOOR has been opened!)")) return true;
        if(on("filterRare") && s.matches("(?:RARE DROP! (?:Beating Heart|Hunk of Blue Ice).*|[^:]+ has obtained (?:Premium Flesh|Beating Heart|Revive Stone)!)")) return true;
        if(on("filterClass") && (s.startsWith("Your class bonuses are doubled") || s.startsWith("You are the only player playing"))) return true;
        if(on("filterStats") && s.matches("\\[(Mage|Tank|Healer|Archer|Berserk)] .+ -> .+")) return true;
        return on("filterFairy") && (s.matches("\\w+ the Fairy: .*") || s.startsWith("Your fairy healed ") || s.matches("[^:]+ fairy healed you for .*"));
    }
    static void terminal(String s) {
        if(s.equals("[BOSS] Storm: I should have known that I stood no chance.")) {phase=0;gate=false;completed.clear();}
        if(s.startsWith("[BOSS] Necron:") || s.startsWith("The Core entrance is opening")) phase=-1;
        if(phase<0) return;
        if(s.equals("The gate has been destroyed!")) gate=true;
        var m=TERMINAL.matcher(s);
        if(!m.matches()) return;
        String name=m.group(1),kind=m.group(2)==null?"device":m.group(2);
        var user=API.getTeammates().stream().filter(p->name.equals(p.getName())).findFirst().orElse(null);
        var player=user==null?null:user.getRealPlayer();
        Point best=null;
        double d=Double.MAX_VALUE;
        int candidates=0;
        for(var p:GOLDOR) if(p.phase==phase && p.kind.equals(kind) && !completed.containsKey(p)) {
            candidates++;
            double dist=player==null?0:player.blockPosition().distSqr(p.block());
            if(dist<d) {d=dist;best=p;}
        }
        if(best!=null && (player!=null || candidates==1)) completed.put(best,name);
        if(m.group(4).equals(m.group(5))) {gate=false;if(++phase>=4) phase=-1;}
    }
    static void drawGoldor() {
        if(phase<0 || !on("goldor.enableGoldorWaypoints")) return;
        for(var p:GOLDOR) if(p.phase==phase && !completed.containsKey(p))
            DungeonSecrets.marker(p.block(),p.name,switch(p.kind){case "device"->0xff54deff;case "lever"->0xffffbc44;default->0xff65f690;},
                number("goldorStyle",0,3),false);
    }
    static List<String> terminals() {
        var rows=new ArrayList<String>();
        if(phase<0 || !on("terminalHud.enableTerminalHud")) return rows;
        rows.add("Goldor   "+(phase+1)+"/4");
        boolean status=on("terminalHud.showTerminalStatus");
        for(var p:GOLDOR) if(p.phase==phase) {
            if(!on("terminalHud.show"+switch(p.kind){case "terminal"->"Terminals";case "lever"->"Levers";default->"Device";})) continue;
            String who=completed.get(p);
            if(!status && who!=null) continue;
            String value=who==null?p.nearest(25):who;
            rows.add((!status?"":who!=null?"✓ ":"• ")+p.name+(on("terminalHud.showPlayerAtTerminal") && !value.isBlank()?"   "+value:""));
        }
        if(on("terminalHud.showGate") && phase<3 && (status || !gate)) rows.add((gate?"✓ ":"• ")+"Gate");
        return rows;
    }
}
