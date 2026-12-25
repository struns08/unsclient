package dev.uns.client.dungeon;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import tech.thatgravyboat.skyblockapi.api.profile.party.PartyAPI;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

public final class DungeonParty {
    private static final Pattern CLASS=Pattern.compile("\\((?:Archer|Berserk|Healer|Tank|Mage) (\\d{1,2})\\)");
    private static final Pattern LOW=Pattern.compile("^\\[[A-Z]] (\\w{1,16}) ([\\d,]+)❤?$");
    private static final Pattern DISBAND=Pattern.compile("^(?:\\[[^]]+] )?(\\w{1,16}) has disbanded the party!$");
    private static final Pattern INVITE=Pattern.compile("(?m)^(?:\\[[^]]+] )?(\\w{1,16}) has invited you to join their party!$");
    private static final Deque<String> invites=new ArrayDeque<>();
    private static final Set<String> low=new HashSet<>();
    private static String previousLeader="",lastLeader="";
    private static long acceptUntil,disbandUntil,nextInvite;
    private static int rings;
    private static boolean reinviting;
    private DungeonParty() {}
    static void reset() {
        rings=0;low.clear();invites.clear();previousLeader=lastLeader="";
        acceptUntil=disbandUntil=nextInvite=0;reinviting=false;
    }
    public static int reparty() {
        var mc=Minecraft.getInstance();
        var api=PartyAPI.INSTANCE;
        var leader=api.getLeader();
        if(!skyblock || !group(72) || mc.player==null || !api.getInParty() || leader==null ||
            !mc.player.getUUID().equals(leader.getUuid()) || !invites.isEmpty()) {
            DungeonRun.local("Enable Dungeon Party and verify that you are the party leader.");return 0;
        }
        var members=new LinkedHashSet<String>();
        for(var p:api.getMembers()) {
            if(p.getUuid()==null || !p.isOnline()) {DungeonRun.local("Missing party data or offline player. Party unchanged.");return 0;}
            if(!p.getUuid().equals(leader.getUuid())) members.add(p.getUuid().toString());
        }
        if(members.isEmpty()) {DungeonRun.local("No teammates to invite.");return 0;}
        invites.addAll(members);
        disbandUntil=System.currentTimeMillis()+5000;
        mc.player.connection.sendCommand("p disband");
        return 1;
    }
    static void chat(String s) {
        long now=System.currentTimeMillis();
        var m=DISBAND.matcher(s);
        if(m.matches()) {
            var player=Minecraft.getInstance().player;
            if(!invites.isEmpty() && now<disbandUntil && player!=null && player.getGameProfile().name().equals(m.group(1))) {
                nextInvite=now+650;reinviting=true;
            } else if(on("acceptReparty") && m.group(1).equals(lastLeader)) {
                previousLeader=lastLeader;acceptUntil=now+6000;
            }
        }
        if(acceptUntil>now && on("acceptReparty")) {
            var invite=INVITE.matcher(s);
            if(invite.find() && invite.group(1).equals(previousLeader)) {
                acceptUntil=0;
                Minecraft.getInstance().player.connection.sendCommand("party accept "+previousLeader);
            }
        }
    }
    static void tick(Minecraft mc) {
        long now=System.currentTimeMillis();
        var party=PartyAPI.INSTANCE;
        var leader=party.getLeader();
        if(leader!=null && leader.getName()!=null) lastLeader=leader.getName();
        if(!invites.isEmpty()) {
            if(!group(72) || !reinviting && now>disbandUntil) invites.clear();
            else if(reinviting && now>=nextInvite) {
                mc.player.connection.sendCommand("party invite "+invites.removeFirst());
                nextInvite=now+650;
                if(invites.isEmpty()) reinviting=false;
            }
        }
        if(!active() || !on("lowHealth") || on("healerOnly") && !"HEALER".equalsIgnoreCase(String.valueOf(API.getDungeonClass()))) {
            rings=0;low.clear();return;
        }
        if(ticks%5!=0) return;
        var board=mc.level.getScoreboard();
        var objective=board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if(objective==null) return;
        var current=new HashSet<String>();
        for(var row:board.listPlayerScores(objective)) {
            var team=board.getPlayersTeam(row.owner());
            if(team==null) continue;
            var parts=Component.empty().append(team.getPlayerPrefix()).append(team.getPlayerSuffix());
            var match=LOW.matcher(clean(parts.getString()));
            if(!match.matches()) continue;
            boolean red=parts.getString().matches(".*§c(?:§.)*[\\d,]+(?:§.)*❤?$") || parts.toFlatList().stream().anyMatch(c->
                c.getStyle().getColor()!=null && c.getStyle().getColor().getValue()==0xff5555 && c.getString().contains(match.group(2)));
            if(!red) continue;
            String name=match.group(1);current.add(name);
            if(!low.contains(name)) {
                title(name+" low · "+match.group(2)+"❤");rings=number("lowRepeat",4,10)+1;
            }
        }
        low.retainAll(current);low.addAll(current);
        if(low.isEmpty()) rings=0;
        if(rings>0) {sound(text("lowSound","block.anvil.land"),(number("lowPitch",5,16)+5)/10f);rings--;}
    }
    static int levelColor(int n) {return n>=50?0xffffaa00:n>=40?0xffdd66ff:n>=30?0xff55eeff:n>=20?0xff55ff77:0xffbbbbbb;}
    public static Component level(Component original) {
        if(!active() || !on("tabLevels") || original==null) return null;
        var m=CLASS.matcher(original.getString());
        if(!m.find()) return null;
        int color=levelColor(Integer.parseInt(m.group(1)));
        var out=Component.empty();
        int index=0;
        for(var part:original.toFlatList()) {
            String s=part.getString();
            int a=Math.clamp(m.start(1)-index,0,s.length()),b=Math.clamp(m.end(1)-index,0,s.length());
            if(a>0) out.append(Component.literal(s.substring(0,a)).setStyle(part.getStyle()));
            if(b>a) out.append(Component.literal(s.substring(a,b)).setStyle(part.getStyle()).withColor(color&0xffffff));
            if(b<s.length()) out.append(Component.literal(s.substring(b)).setStyle(part.getStyle()));
            index+=s.length();
        }
        return out;
    }
}
