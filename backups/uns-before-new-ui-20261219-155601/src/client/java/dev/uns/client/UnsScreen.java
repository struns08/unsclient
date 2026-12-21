package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class UnsScreen extends Screen {
    private static final int SIDE=0xff141726, PANEL=0xff1c2033, CARD=0xff181c2e,
        BORDER=0xff333952, TEXT=0xffeef0ff, MUTED=0xffaeb5d2, DIM=0xff767f9f,
        ACCENT=0xffa997ff, SELECT=0xff343052, LINE=0xff30364c;
    private static final int[] COLORS={0xff53cbb7,0xfff4b663,0xffdf8067,0xff81a8d2,0xffa8bf79,0xffb995cb};
    private static final int VIEW_W=1292, ORIGIN=208;
    private static final int[] NAV_X={392,508,634,766};
    private enum Page { PROFILE, MODULES, WEBHOOKS, SETTINGS }
    private Page page=Page.values()[UnsClient.STATS.option("lastPage",0,Page.values().length)];
    private final SmoothCanvas g=new SmoothCanvas();
    private final DashboardTexture surface=new DashboardTexture();
    private float scale, h, scroll, targetScroll, maxScroll, offset;
    private int panelX,panelY,panelWidth,panelHeight;
    private long pageStarted=System.nanoTime(), animationUntil=pageStarted+300_000_000L, lastDraw;
    private String lastSignature="";
    private boolean wasAnimating;
    private final float[] navHover=new float[4];
    private final float[] switchLevel=new float[22];
    private final float[] switchHover=new float[22];
    private int slayerConfigPage;
    private boolean moduleEnabled(int i) {
        return switch(i) {
            case 0 -> UnsClient.STATS.trackPlaytime;
            case 1 -> UnsClient.STATS.trackLocations;
            case 2 -> UnsClient.STATS.commissionMarkers;
            case 9 -> UnsClient.STATS.autoClickEnabled();
            case 10 -> UnsClient.STATS.flag("experiments",false);
            case 11 -> UnsClient.STATS.flag("particles",false);
            case 12 -> UnsClient.STATS.flag("ghosts",false);
            case 13 -> UnsClient.STATS.flag("bars",false);
            case 14 -> UnsClient.STATS.flag("rarity",false);
            case 15 -> UnsClient.STATS.flag("hideThirdPerson",false);
            case 16 -> UnsClient.STATS.flag("abilityReady",false);
            case 17 -> UnsClient.STATS.flag("entityGlow",false);
            case 18 -> Freelook.active();
            case 19 -> UnsClient.STATS.flag("hidePlayerFire",false);
            case 20 -> UnsClient.STATS.flag("slayer",false);
            case 21 -> UnsClient.STATS.flag("dropAlerts",false);
            default -> UnsClient.STATS.extra(i-3);
        };
    }
    private float frameDt;
    private long frameNow;
    private double mx,my;
    private boolean searchFocus, binding, selectAll, autoConfig, autoBinding, draggingCps;
    private boolean glowEditing,glowSelectAll,freelookBinding;
    private String glowDraft="";
    private int glowCursor;
    private int miningConfig=-1;
    private int configRevision;
    private int placeScroll;
    private boolean shareConfirm;
    private String query="";
    private float xOffset;
    private String bindNotice="";
    private int changelogVersion;
    private final List<Hit> hits=new ArrayList<>();
    private record Hit(float x,float y,float w,float h,Runnable action) {
        boolean contains(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }
    public UnsScreen() { super(Component.literal("Uns")); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
        // The dashboard supplies its own overlay over the live world.
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
        if(width<=0 || height<=0) return;
        // Size in Minecraft GUI units so the user's GUI scale is respected.
        float fit=Math.min(880f/VIEW_W,Math.min(width*.88f/VIEW_W,height*.86f/800f));
        panelWidth=Math.max(1,Math.round(VIEW_W*fit));
        panelHeight=Math.max(1,Math.round(800*fit));
        panelX=(width-panelWidth)/2; panelY=(height-panelHeight)/2;
        scale=panelWidth/(float)VIEW_W;
        h=800; mx=(mouseX-panelX)/scale+ORIGIN; my=(mouseY-panelY)/scale;
        long now=System.nanoTime();
        if(Math.abs(targetScroll-scroll)>0.15f) {
            scroll+=(targetScroll-scroll)*0.32f;
            animationUntil=now+100_000_000L;
        } else scroll=targetScroll;
        String signature=page+"|"+query+"|"+binding+"|"+bindNotice+"|"+changelogVersion+"|"+searchFocus+"|"+selectAll+"|"+scroll+"|"
            +hoverKey()+"|"+width+"|"+height+"|"+(page==Page.PROFILE?UnsClient.STATS.seconds:0)+"|"+UnsClient.STATS.starts
            +"|"+UnsClient.STATS.trackPlaytime+"|"+UnsClient.STATS.trackLocations+"|"+UnsClient.STATS.commissionMarkers
            +"|"+java.util.stream.IntStream.range(0,6).mapToObj(i->""+UnsClient.STATS.extra(i)).toList()
            +"|"+java.util.stream.IntStream.range(0,3).mapToObj(i->""+UnsClient.STATS.hudAnchor(i)).toList()
            +"|"+UnsClient.STATS.autoClickEnabled()+"|"+autoConfig+"|"+autoBinding+"|"+UnsClient.STATS.clickRate()+"|"+UnsClient.autoClickKey.getTranslatedKeyMessage().getString()
            +"|"+miningConfig+"|"+shareConfirm+"|"+UnsClient.STATS.emissariesOnlyDone()+"|"+UnsClient.STATS.crystalSharing()+"|"+CrystalSharing.status();
        signature+="|"+java.util.stream.IntStream.rangeClosed(10,21).mapToObj(i->""+moduleEnabled(i)).toList()
            +"|"+slayerConfigPage
            +"|"+VisualFeatures.ghostColor()+"|"+UnsClient.STATS.option("healthColor",2,8)
            +"|"+UnsClient.STATS.option("manaColor",4,8)+"|"+UnsClient.STATS.option("barPosition",0,3)
            +"|"+UnsClient.STATS.option("barScale",1,3)+"|"+UnsClient.STATS.flag("blockWrong",true)
            +"|"+UnsClient.STATS.flag("ghostThroughWalls",true)+"|"+UnsClient.STATS.option("placeSort",0,3)
            +"|"+UnsClient.STATS.flag("thirdPersonItem",false)+"|"+UnsClient.STATS.option("abilitySize",1,7)
            +"|"+UnsClient.STATS.option("abilityVolume",2,12)
            +"|"+UnsClient.STATS.option("abilityDuration",1,3)+"|"+configRevision
            +"|"+glowEditing+"|"+glowSelectAll+"|"+glowDraft+"|"+glowCursor+"|"+freelookBinding+"|"+placeScroll;
        boolean animating=now<animationUntil;
        if((!signature.equals(lastSignature) || animating || wasAnimating) && now-lastDraw>=25_000_000L) {
            int tw=Math.max(VIEW_W,Math.min(2304,panelWidth*minecraft.getWindow().getGuiScale()));
            int th=Math.round(tw*800/(float)VIEW_W);
            surface.resize(tw,th);
            g.begin(surface.pixels(),surface.width(),surface.height(),tw/(float)VIEW_W);
            g.pose().pushMatrix(); g.pose().translate(-ORIGIN,0);
            drawDashboard(now);
            g.pose().popMatrix();
            g.end();
            surface.upload();
            lastSignature=signature; lastDraw=now; wasAnimating=animating;
        }
        graphics.fill(0,0,width,height,0x660b0d16);
        surface.draw(graphics,panelX,panelY,panelWidth,panelHeight);
        if(page==Page.PROFILE && minecraft.player!=null) {
            float progress=Math.min(1,Math.max(0,(now-pageStarted)/260_000_000f));
            float slide=(1-(1-(float)Math.pow(1-progress,3)))*14;
            int hx=panelX+Math.round((268+slide-ORIGIN)*scale),hy=panelY+Math.round((131-scroll)*scale);
            PlayerFaceExtractor.extractRenderState(graphics,minecraft.player.getSkin(),hx,hy,Math.max(1,Math.round(60*scale)));
        }
    }
    private int hoverKey() {
        if(my>=9 && my<49) for(int i=0;i<NAV_X.length;i++)
            if(mx>=NAV_X[i] && mx<NAV_X[i]+112) return i+1;
        if(my>=9 && my<49 && mx>=906 && mx<1038) return 8;
        if(page==Page.PROFILE && mx>=300 && mx<=1442 && my+scroll>=344 && my+scroll<=476)
            return 20+(int)Math.round((mx-300)*29/1142);
        if(page==Page.MODULES) for(int i=0;i<hits.size();i++)
            if(hits.get(i).contains(mx,my)) return 100+i;
        return 0;
    }
    private void drawDashboard(long now) {
        hits.clear(); offset=0;
        float elapsed=(now-lastDraw)/1_000_000_000f;
        float dt=elapsed>0.1f?0.025f:Math.max(0.016f,elapsed);
        frameDt=dt; frameNow=now;
        for(int i=0;i<navHover.length;i++) {
            float target=mx>=NAV_X[i] && mx<NAV_X[i]+112 && my>=9 && my<49 ? 1 : 0;
            navHover[i]+=(target-navHover[i])*Math.min(1,dt*14);
            if(Math.abs(target-navHover[i])>0.015f) animationUntil=Math.max(animationUntil,now+100_000_000L);
        }
        for(int i=0;i<switchLevel.length;i++) {
            float target=moduleEnabled(i)?1:0;
            if(page!=Page.MODULES) { switchLevel[i]=target; switchHover[i]=0; continue; }
            switchLevel[i]+=(target-switchLevel[i])*Math.min(1,dt*16);
            if(Math.abs(target-switchLevel[i])>0.005f) animationUntil=Math.max(animationUntil,now+100_000_000L);
        }
        round(220,0,1268,h,14,SIDE);
        topbar();
        round(220,65,1268,h-71,8,BORDER);
        round(221,66,1266,h-73,7,PANEL);
        g.clip(222,page==Page.MODULES?148:67,1264,h-(page==Page.MODULES?156:75));
        float progress=Math.min(1,Math.max(0,(now-pageStarted)/260_000_000f));
        float ease=1-(float)Math.pow(1-progress,3);
        g.pose().pushMatrix(); xOffset=(1-ease)*14; g.pose().translate(xOffset,-scroll); offset=-scroll;
        float bottom=switch(page) {
            case PROFILE -> profile();
            case MODULES -> modules();
            case WEBHOOKS -> webhooks();
            case SETTINGS -> settings();
        };
        g.pose().popMatrix(); offset=0; xOffset=0;
        g.unclip();
        if(page==Page.MODULES) moduleSearch();
        if(autoConfig || miningConfig>=0) configDialog();
        maxScroll=Math.max(0,bottom-(h-12));
        scroll=Math.min(scroll,maxScroll);
        targetScroll=Math.min(targetScroll,maxScroll);
        if(maxScroll>0) {
            float track=h-82, thumb=Math.max(28,track*track/(track+maxScroll));
            round(1478,69+(track-thumb)*scroll/maxScroll,6,thumb,3,0xff58736f);
        }
    }
    private void rect(float x,float y,float w,float h,int c) {
        g.fill(x,y,w,h,c);
    }
    private void round(float x,float y,float w,float h,float r,int c) {
        g.round(x,y,w,h,r,c);
    }
    private void border(float x,float y,float w,float h,float r,int c) {
        // A thin outline with the same rounded corners as the card.
        round(x,y,w,h,r,c); round(x+1,y+1,w-2,h-2,Math.max(0,r-1),CARD);
    }
    private void panel(float x,float y,float w,float h) { border(x,y,w,h,13,BORDER); }
    private float tw(String s,float size,boolean bold) { return g.textWidth(s,size,bold); }
    private void txt(String s,float x,float y,float size,int color,boolean bold) {
        g.text(s,x,y,size,color,bold);
    }
    private void clipped(String s,float x,float y,float width,float size,int color,boolean bold) {
        if(tw(s,size,bold)>width) {
            while(!s.isEmpty() && tw(s+"...",size,bold)>width) s=s.substring(0,s.length()-1);
            s+="...";
        }
        txt(s,x,y,size,color,bold);
    }
    private void description(String s,float x,float y,float width) {
        String line="";
        int row=0;
        for(String word:s.split(" ")) {
            String next=line.isEmpty()?word:line+" "+word;
            if(!line.isEmpty() && tw(next,14,false)>width) {
                txt(line,x,y+row*17,14,MUTED,false);
                if(++row==2) return;
                line=word;
            } else line=next;
        }
        if(!line.isEmpty()) clipped(line,x,y+row*17,width,14,MUTED,false);
    }
    private void hit(float x,float y,float w,float h,Runnable action) {
        float sy=y+offset;
        if(offset!=0 || y>=66) {
            float top=Math.max(sy,page==Page.MODULES && offset!=0?148:66), end=Math.min(sy+h,this.h-7);
            if(end<=top) return;
            hits.add(new Hit(x+xOffset,top,w,end-top,action));
        } else hits.add(new Hit(x+xOffset,sy,w,h,action));
    }
    private void go(Page p) {
        page=p; scroll=0; targetScroll=0; maxScroll=0; query=""; focusSearch(false); binding=false; bindNotice="";
        UnsClient.STATS.setOption("lastPage",p.ordinal());UnsClient.STATS.save();
        pageStarted=System.nanoTime(); animationUntil=pageStarted+300_000_000L;
    }
    private void focusSearch(boolean value) {
        if(searchFocus!=value) {
            searchFocus=value;
            if(!value) selectAll=false;
            minecraft.onTextInputFocusChange(this,value);
        }
    }
    private void openHudEditor() { minecraft.gui.setScreen(new HudEditorScreen(this)); }
    private void topbar() {
        round(220,0,1268,58,12,PANEL);
        rect(232,56,1244,1,BORDER);
        // A cut-corner monogram gives Uns its own visual mark.
        line(244,29,257,16,2,ACCENT); line(257,16,270,29,2,ACCENT);
        line(270,29,257,42,2,ACCENT); line(257,42,244,29,2,ACCENT);
        round(253,25,8,8,2,0xff53cbb7);
        txt("Uns",281,17,24,TEXT,true);
        rect(370,16,1,26,BORDER);
        String[] titles={"Profile","Modules","Webhooks","Settings"};
        String[] icons={"user","grid","globe","gear"};
        for(Page p:Page.values()) {
            int i=p.ordinal(),x=NAV_X[i];
            if(page==p) {
                round(x,9,112,40,10,SELECT);
                round(x+32,46,48,2,1,ACCENT);
            } else if(navHover[i]>.01f)
                round(x,9,112,40,10,((int)(navHover[i]*100)<<24)|0x414361);
            icon(icons[i],x+10,20,17,page==p?ACCENT:MUTED);
            txt(titles[i],x+33,19,15,page==p?ACCENT:MUTED,page==p);
            hit(x,9,112,40,()->go(p));
        }
        round(906,12,132,34,8,CARD);
        icon("hud",917,21,16,MUTED);
        txt("HUD layout",940,20,14,MUTED,false);
        hit(906,9,132,40,this::openHudEditor);
        round(1048,12,146,34,8,CARD);
        icon("cube",1059,21,16,ACCENT);
        txt("Item browser",1083,20,14,TEXT,false);
        hit(1048,9,146,40,()->minecraft.gui.setScreen(new ItemBrowserScreen(this)));
        if(page==Page.SETTINGS) {
            round(1209,12,263,34,8,searchFocus?ACCENT:BORDER); round(1210,13,261,32,7,CARD);
            icon("search",1220,22,13,DIM);
            String hint="Search settings...";
            clipped(query.isEmpty()?hint:query,1240,20,220,13,query.isEmpty()?DIM:TEXT,false);
            hit(1209,12,263,34,()->focusSearch(true));
        } else {
            round(1328,16,140,26,13,SELECT);
            txt("SKYBLOCK CLIENT",1341,22,12,ACCENT,true);
        }
    }
    private float profile() {
        panel(244,88,730,168);
        for(int i=0;i<4;i++) {
            float radius=48-i*10;
            g.arc(908,171,radius,radius-1,0,360,0x554c4779);
        }
        round(904,167,8,8,4,ACCENT);
        rect(260,104,4,22,ACCENT);
        txt("PLAYER OVERVIEW",274,106,12,DIM,true);
        avatar(262,125,72);
        String name=minecraft.player==null?"player":minecraft.player.getName().getString();
        clipped("Welcome back, "+name+"!",350,129,490,25,TEXT,true);
        txt("You've played "+duration(UnsClient.STATS.daily(LocalDate.now()))+" today.",350,164,15,MUTED,false);
        round(350,199,68,24,7,SELECT); txt("LOCAL",361,203,12,ACCENT,true);
        txt("Minecraft 26.3",430,203,13,DIM,false);
        String[] names={"Playtime","Client Starts","Profit","EXP Gained"};
        String[] values={duration(UnsClient.STATS.seconds),Long.toString(UnsClient.STATS.starts),"Soon!","Soon!"};
        String[] icons={"power","flag","cube","up"};
        int[] colors={0xff53cbb7,ACCENT,0xffdf8067,0xff81a8d2};
        for(int i=0;i<4;i++) {
            float x=986+(i%2)*249,y=88+(i/2)*88;
            panel(x,y,237,80);
            icon(icons[i],x+14,y+14,17,colors[i]);
            txt(names[i],x+39,y+12,13,MUTED,false);
            txt(values[i],x+15,y+36,23,TEXT,true);
        }
        panel(244,270,1228,244);
        txt("ACTIVITY",262,285,12,ACCENT,true);
        txt("Daily playtime over the last 30 days",262,304,14,MUTED,false);
        activity(300,344,1142,132);
        panel(244,528,486,250);
        txt("TIME BY PLACE",262,544,12,ACCENT,true);
        int sort=UnsClient.STATS.option("placeSort",0,3);
        String sortLabel=new String[]{"Time ↓","Time ↑","Name A-Z"}[sort];
        round(620,537,92,26,7,SELECT);txt(sortLabel,628,542,12,ACCENT,true);
        hit(620,537,92,26,()->{placeScroll=0;UnsClient.STATS.setOption("placeSort",(sort+1)%3);UnsClient.STATS.save();});
        txt("Your all-time location mix",262,563,14,MUTED,false);
        places(330,664,418,610,712);
        panel(742,528,730,250);
        txt("CHANGELOGS",760,544,12,ACCENT,true);
        txt("Latest client releases",760,563,14,MUTED,false);
        round(760,595,112,28,8,SELECT);
        txt("Coming soon",772,601,13,ACCENT,true);
        txt("Release notes will appear here.",760,637,16,MUTED,false);
        return 790;
    }
    private void activity(int x,int y,int w,int height) {
        for(int i=0;i<3;i++) {
            int yy=y+i*height/2;
            rect(x,yy,w,1,LINE);
        }
        long[] vals=new long[30]; long peak=60;
        LocalDate today=LocalDate.now();
        for(int i=0;i<30;i++) { vals[i]=UnsClient.STATS.daily(today.minusDays(29-i)); peak=Math.max(peak,vals[i]); }
        txt(shortDuration(peak),x-38,y-5,11,DIM,false);
        txt(shortDuration(peak/2),x-38,y+height/2-5,11,DIM,false);
        txt("0",x-14,y+height-5,11,DIM,false);
        float[] xs=new float[30], ys=new float[30];
        for(int i=0;i<30;i++) {
            xs[i]=x+w*i/29f;
            ys[i]=y+height-(float)(height*vals[i]/(double)peak);
        }
        g.chart(xs,ys,y+height,ACCENT);
        txt(today.minusDays(29).format(DateTimeFormatter.ofPattern("MMM d",Locale.ENGLISH)),x,y+height+8,11,DIM,false);
        txt(today.minusDays(15).format(DateTimeFormatter.ofPattern("MMM d",Locale.ENGLISH)),x+w/2-20,y+height+8,11,DIM,false);
        txt(today.format(DateTimeFormatter.ofPattern("MMM d",Locale.ENGLISH)),x+w-35,y+height+8,11,DIM,false);
        if(mx>=x && mx<=x+w && my>=y+offset && my<=y+height+offset) {
            int i=Math.max(0,Math.min(29,(int)Math.round((mx-x)*29/w)));
            // Tooltip coordinates are in the scrolling content space.
            tooltip(today.minusDays(29-i)+"  "+duration(vals[i]),Math.min(x+w*i/29f+8,x+w-180),y+8);
        }
    }
    private void places(int cx,int cy,int legendX,int legendY,int right) {
        var ranked=new ArrayList<>(UnsClient.STATS.locations().entrySet());
        ranked.sort(Map.Entry.<String,Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey));
        long total=ranked.stream().mapToLong(Map.Entry::getValue).sum();
        int count=ranked.size(),segments=Math.min(count,6);
        Map<String,Integer> colors=new HashMap<>();
        long[] values=new long[segments];
        for(int i=0;i<count;i++) {
            int colorIndex=count>6?Math.min(i,5):i;
            colors.put(ranked.get(i).getKey(),COLORS[colorIndex]);
            values[colorIndex]+=ranked.get(i).getValue();
        }
        g.arc(cx,cy,72,50,0,360,BORDER);
        double start=0;
        for(int i=0;i<segments;i++) {
            double end=total==0?start:start+values[i]/(double)total;
            g.arc(cx,cy,72,50,(float)(start*360),(float)((end-start)*360),COLORS[i]);
            start=end;
        }
        String d=duration(total);
        txt("TOTAL",cx-tw("TOTAL",10,true)/2,cy-18,10,DIM,true);
        txt(d,cx-tw(d,15,true)/2,cy-1,15,TEXT,true);
        int sort=UnsClient.STATS.option("placeSort",0,3);
        Comparator<Map.Entry<String,Long>> order=switch(sort) {
            case 1 -> Map.Entry.comparingByValue();
            case 2 -> Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER);
            default -> Map.Entry.<String,Long>comparingByValue().reversed();
        };
        ranked.sort(order.thenComparing(Map.Entry::getKey));
        int visible=6;
        placeScroll=Math.max(0,Math.min(placeScroll,Math.max(0,count-visible)));
        if(count==0) txt("No locations yet",legendX,legendY+34,14,MUTED,false);
        for(int i=0;i<Math.min(visible,count);i++) {
            var entry=ranked.get(i+placeScroll);
            float y=legendY+i*24;
            round(legendX,y+4,8,8,4,colors.get(entry.getKey()));
            String time=duration(entry.getValue());
            float timeX=right-tw(time,12,true);
            clipped(entry.getKey(),legendX+13,y,Math.max(12,timeX-legendX-19),12,MUTED,false);
            txt(time,timeX,y,12,TEXT,true);
        }
        if(count>visible) {
            float track=visible*24-4, thumb=Math.max(15,track*visible/count);
            round(right+7,legendY,3,track,2,LINE);
            round(right+7,legendY+(track-thumb)*placeScroll/(count-visible),3,thumb,2,DIM);
        }
    }
    private void moduleSearch() {
        round(244,82,1228,60,12,CARD);
        icon("search",261,102,20,ACCENT);
        txt("Module library",292,91,18,TEXT,true);
        txt("Find and configure your features",292,115,13,MUTED,false);
        round(1000,94,452,36,9,searchFocus?ACCENT:BORDER);
        round(1001,95,450,34,8,SIDE);
        icon("search",1013,104,15,DIM);
        clipped(query.isEmpty()?"Search modules...":query,1037,102,395,15,query.isEmpty()?DIM:TEXT,false);
        hit(1000,94,452,36,()->focusSearch(true));
    }
    private static final String[] MODULE_NAMES={
        "Playtime tracker","Location tracker","Commissions Markers","Emissary Markers","Fetchur Solver",
        "Puzzler Solver","Commission HUD","Powder HUD","Crystal Hollows Minimap","Auto Clicker",
        "Experimentation Solver","Block Breaking Particles","Ghost Highlighter","Health & Mana Bars",
        "Item Rarity","Hide Player in Third Person","Ability Ready","Entity Glow","Freelook","Hide Player Fire","Slayer Assist","Rare Drop Alerts"
    };
    private static final String[] MODULE_DESCRIPTIONS={
        "Tracks time spent in a world and shows daily activity.",
        "Tracks time in recognized Hypixel SkyBlock locations.",
        "Shows landmarks for active mining commissions.",
        "Marks Dwarven Mines emissary locations.",
        "Displays the answer to Fetchur's daily clue in chat.",
        "Marks the block indicated by Puzzler.",
        "Shows current commissions in a styled panel.",
        "Shows powder balances from the player list.",
        "Maps nearby terrain in the Crystal Hollows.",
        "Repeats left click while the bound key is held.",
        "Highlights Chronomatron, Ultrasequencer and Superpairs solutions.",
        "Shows block destruction particles in SkyBlock when enabled.",
        "Highlights creepers in the Dwarven Mines.",
        "Displays health and mana bars above the hotbar.",
        "Colors items in inventory, Ender Chest and backpacks.",
        "Hides your character in third-person view.",
        "Announces when a mining ability becomes available.",
        "Outlines entities matching your configured names.",
        "Orbit the camera independently of your character.",
        "Hides burning player flames and the first-person fire overlay.",
        "Displays Slayer progress, boss highlights and encounter alerts.",
        "Shows rare drops, rewards, pets and crops on screen."
    };
    private static final int[][] MODULE_GROUPS={{0,1},{2,3,4,5,6,7,8},{20},{9,15,18},{10},{11,12,13,14,17,19},{16,21}};
    private static final String[] GROUP_NAMES={"General","Mining","Combat","Utility","Experiments","Visuals","Notifications"};
    private float modules() {
        g.pose().pushMatrix();g.pose().translate(0,66);offset+=66;
        float y=90;
        boolean any=false;
        for(int group=0;group<MODULE_GROUPS.length;group++) {
            List<Integer> visible=new ArrayList<>();
            for(int index:MODULE_GROUPS[group])
                if(matches(MODULE_NAMES[index]+" "+MODULE_DESCRIPTIONS[index]+" "+GROUP_NAMES[group])) visible.add(index);
            if(visible.isEmpty()) continue;
            any=true;
            String title=GROUP_NAMES[group];
            txt(title,244,y,19,TEXT,true);
            float lineStart=258+tw(title,19,true);
            rect(lineStart,y+12,1472-lineStart,1,LINE);
            y+=38;
            for(int n=0;n<visible.size();n++) {
                int index=visible.get(n);
                moduleTile(index,244+(n%4)*310,y+(n/4)*126);
            }
            y+=((visible.size()+3)/4)*126+18;
        }
        if(!any) txt("No modules match your search.",244,100,15,MUTED,false);
        g.pose().popMatrix();offset-=66;
        return y+66;
    }
    private boolean hasConfig(int index) {
        return index==3 || index==8 || index==9 || index==10 || index==12 || index==13 || index==15 || index==16 || index==17 || index==18 || index==20 || index==21;
    }
    private void moduleTile(int index,float x,float y) {
        float w=298, height=110;
        boolean enabled=moduleEnabled(index);
        boolean hover=mx>=x+xOffset && mx<x+w+xOffset && my>=y+offset && my<y+height+offset;
        int tint=switch(index) {
            case 2,3,4,5,6,7,8 -> 0xff53cbb7;
            case 10 -> 0xffd18be4;
            case 12 -> 0xffdf8067;
            default -> ACCENT;
        };
        border(x,y,w,height,12,hover?blend(BORDER,tint):BORDER);
        String symbol=switch(index) {
            case 0,16 -> "power";
            case 1,2,3,5 -> "pin";
            case 9 -> "flag";
            case 12 -> "warning";
            case 15 -> "user";
            case 17 -> "warning";
            case 18 -> "search";
            default -> "grid";
        };
        icon(symbol,x+15,y+18,17,enabled?tint:DIM);
        float available=w-57-(hasConfig(index)?27:8);
        clipped(MODULE_NAMES[index],x+39,y+17,available,15,TEXT,true);
        description(MODULE_DESCRIPTIONS[index],x+15,y+48,w-30);
        if(enabled) round(x+15,y+4,28,2,1,tint);
        hit(x,y,w,height,()->toggleModule(index));
        if(hasConfig(index)) {
            icon("gear",x+w-26,y+18,16,DIM);
            hit(x+w-34,y+8,30,34,()->{
                if(index==9) {autoConfig=true;autoBinding=false;}
                else {miningConfig=index;shareConfirm=false;slayerConfigPage=0;}
            });
        }

    }
    private void toggleModule(int index) {
        switch(index) {
            case 0 -> UnsClient.STATS.trackPlaytime=!UnsClient.STATS.trackPlaytime;
            case 1 -> UnsClient.STATS.trackLocations=!UnsClient.STATS.trackLocations;
            case 2 -> UnsClient.STATS.commissionMarkers=!UnsClient.STATS.commissionMarkers;
            case 9 -> UnsClient.STATS.toggleAutoClick();
            case 10,11,12,13,14 -> {
                String[] keys={"experiments","particles","ghosts","bars","rarity"};
                UnsClient.STATS.setFlag(keys[index-10],!moduleEnabled(index));
            }
            case 15,16 -> UnsClient.STATS.setFlag(index==15?"hideThirdPerson":"abilityReady",!moduleEnabled(index));
            case 17 -> UnsClient.STATS.setFlag("entityGlow",!moduleEnabled(index));
            case 18 -> Freelook.toggle();
            case 19 -> UnsClient.STATS.setFlag("hidePlayerFire",!moduleEnabled(index));
            case 20 -> UnsClient.STATS.setFlag("slayer",!moduleEnabled(index));
            case 21 -> UnsClient.STATS.setFlag("dropAlerts",!moduleEnabled(index));
            default -> UnsClient.STATS.toggleExtra(index-3);
        }
        animationUntil=System.nanoTime()+250_000_000L;
        UnsClient.STATS.save();
    }
    private void drawSwitch(float x,float y,float level,float hover) {
        int track=interpolate(0xff414963,ACCENT,level);
        if(hover>0.01f) round(x-2,y-2,50,28,14,((int)(hover*65)<<24)|0xa997ff);
        round(x,y,46,24,12,track);
        float knob=x+3+22*level;
        round(knob,y+3,18,18,9,interpolate(0xff22283c,0xfff0eaff,level));
    }
    private void configHit(float x,float y,float w,float h,Runnable action) {
        hit(x,y,w,h,()->{
            action.run();
            configRevision++;
            UnsClient.STATS.save();
            animationUntil=System.nanoTime()+180_000_000L;
        });
    }
    private void configDialog() {
        hits.clear();
        int index=autoConfig?9:miningConfig;
        String title=switch(index) {
            case 3 -> "Emissary Markers";case 8 -> "Crystal Hollows Minimap";case 9 -> "Auto Clicker";
            case 10 -> "Experimentation Solver";case 12 -> "Ghost Highlighter";
            case 13 -> "Health & Mana Bars";case 15 -> "Hide Player in Third Person";
            case 16 -> "Ability Ready";case 17 -> "Entity Glow";case 18 -> "Freelook";case 20 -> "Slayer Assist";case 21 -> "Rare Drop Alerts";default -> "Module settings";
        };
        round(220,0,1268,h,14,0xb0101220);
        float extra=index==16 || index==20?104:0;
        round(386,112,916,568+extra,18,0xff111522);
        border(390,116,908,560+extra,16,BORDER);
        round(418,140,42,42,11,SELECT);
        icon("gear",429,151,20,ACCENT);
        txt(title,474,140,24,TEXT,true);
        txt("Module settings",474,174,14,MUTED,false);
        round(1240,143,34,34,9,CARD);
        txt("×",1251,148,18,MUTED,true);
        configHit(1240,143,34,34,this::closeConfig);
        rect(418,210,852,1,LINE);
        txt("OPTIONS",418,226,12,ACCENT,true);
        switch(index) {
            case 3 -> {
                boolean done=UnsClient.STATS.emissariesOnlyDone();
                configChoices(254,"Visibility","When to show markers",new String[]{"Always","After completion"},
                    done?1:0,i->UnsClient.STATS.setEmissariesOnlyDone(i==1));
                boolean closest=UnsClient.STATS.flag("emissaryClosest",false);
                configToggle(340,"Closest only","Show the nearest emissary to your position.",closest,
                    ()->UnsClient.STATS.setFlag("emissaryClosest",!closest));
            }
            case 8 -> {
                configNote(254,"Waypoint sharing","Sharing stays enabled while the minimap is active.",
                    "Lobby IDs and discovered coordinates are shared with hysky.de.");
                configNote(354,"Connection","Status: "+CrystalSharing.status(),
                    "Authentication uses your profile ID, public key and signed verification data.");
            }
            case 9 -> {
                String key=autoBinding?"Press a key or mouse button":
                    UnsClient.autoClickKey.isUnbound()?"Not bound":UnsClient.autoClickKey.getTranslatedKeyMessage().getString();
                configBox(254,70);
                txt("Hold key",438,267,16,TEXT,true);
                txt("Hold to repeat left click.",438,292,13,MUTED,false);
                configButton(900,270,246,36,key,autoBinding);
                configHit(900,270,246,36,()->autoBinding=true);
                configButton(1156,270,94,36,"Clear",false);
                configHit(1156,270,94,36,()->setAutoKey(InputConstants.UNKNOWN));
                configBox(338,124);
                txt("Click rate",438,352,16,TEXT,true);
                int cps=UnsClient.STATS.clickRate();
                txt(cps+" CPS",1176,352,16,ACCENT,true);
                round(446,408,800,7,4,BORDER);
                float knob=446+800*(cps-1)/9f;
                round(446,408,Math.max(7,knob-446),7,4,ACCENT);
                round(knob-8,401,16,21,8,ACCENT);
                txt("1 CPS",438,432,12,DIM,false);
                txt("10 CPS",1210,432,12,DIM,false);
                txt("Timing variation remains fixed at ±10%.",438,484,14,MUTED,false);
            }
            case 10 -> {
                boolean block=UnsClient.STATS.flag("blockWrong",true);
                configToggle(254,"Block incorrect clicks","Prevent clicks on incorrect experiment tiles.",block,
                    ()->UnsClient.STATS.setFlag("blockWrong",!block));
            }
            case 12 -> {
                configColor(254,"Glow color","ghostColor",0);
                configNote(340,"Rendering","Uses Minecraft's native glowing outline.",
                    "The selected color applies to ghosts in the Dwarven Mines.");
            }
            case 13 -> {
                configColor(254,"Health color","healthColor",2);
                configColor(336,"Mana color","manaColor",4);
                configBox(418,70);
                txt("Position and size",438,431,16,TEXT,true);
                txt("Move and resize each bar in the HUD editor.",438,456,13,MUTED,false);
                configButton(1060,435,190,36,"Open HUD editor",false);
                configHit(1060,435,190,36,()->minecraft.gui.setScreen(new HudEditorScreen(this)));
            }
            case 15 -> {
                boolean item=UnsClient.STATS.flag("thirdPersonItem",false);
                configToggle(254,"Render held items","Keep the held item visible while your body is hidden.",item,
                    ()->UnsClient.STATS.setFlag("thirdPersonItem",!item));
            }
            case 16 -> {
                configColor(250,"Title color","abilityColor",1);
                String[] durations={"2 sec","3 sec","5 sec"};
                configChoices(324,"Duration","Time the title stays on screen",durations,
                    UnsClient.STATS.option("abilityDuration",1,3),i->UnsClient.STATS.setOption("abilityDuration",i));
                String[] sizes={"75%","100%","125%","150%","200%","225%","250%"};
                configChoices(398,"Title size","Screen width limits the maximum size",sizes,
                    UnsClient.STATS.option("abilitySize",1,7),i->UnsClient.STATS.setOption("abilitySize",i));
                int sound=UnsClient.STATS.option("abilitySound",2,AbilityReady.SOUNDS.length);
                configBox(472,70);
                txt("Sound",438,484,16,TEXT,true);
                txt("Choose and preview a notification",438,510,13,MUTED,false);
                configButton(900,489,42,36,"<",false);
                configHit(900,489,42,36,()->changeAbilitySound(sound-1));
                round(950,489,126,36,8,SELECT);
                txt(AbilityReady.SOUNDS[sound],960,498,15,TEXT,true);
                configButton(1084,489,42,36,">",false);
                configHit(1084,489,42,36,()->changeAbilitySound(sound+1));
                configButton(1134,489,116,36,"Preview",false);
                configHit(1134,489,116,36,()->AbilityReady.playSound(sound));
                configBox(546,70);
                txt("Sound volume",438,558,16,TEXT,true);
                txt("Adjust in 25% steps, up to 300%.",438,584,13,MUTED,false);
                configButton(900,563,42,36,"<",false);
                configHit(900,563,42,36,()->changeAbilityVolume(-1));
                round(950,563,126,36,8,SELECT);
                txt(AbilityReady.volumePercent()+"%",966,572,15,TEXT,true);
                configButton(1084,563,42,36,">",false);
                configHit(1084,563,42,36,()->changeAbilityVolume(1));
                configButton(1134,563,116,36,"Preview",false);
                configHit(1134,563,116,36,()->AbilityReady.playSound(sound));
                boolean chat=UnsClient.STATS.flag("abilityChat",true);
                configToggle(620,"Chat message","Show the local Uns message when an ability is ready.",chat,
                    ()->UnsClient.STATS.setFlag("abilityChat",!chat));
            }
            case 17 -> {
                configBox(254,70);
                txt("Entity names",438,266,16,TEXT,true);
                txt(glowEditing?"Edit names, then apply.":"Comma-separated SkyBlock names.",438,292,13,MUTED,false);
                if(glowEditing) {
                    round(700,270,326,36,8,ACCENT);round(701,271,324,34,7,CARD);
                    int start=glowVisibleStart();
                    String shown=glowDraft.substring(start);
                    while(!shown.isEmpty() && tw(shown,14,false)>306) shown=shown.substring(0,shown.length()-1);
                    txt(shown.isEmpty()?"Enter names...":shown,711,279,14,glowSelectAll?ACCENT:TEXT,false);
                    float caret=711+tw(glowDraft.substring(start,glowCursor),14,false);
                    rect(caret,278,1,20,ACCENT);
                    hit(700,270,326,36,()->{
                        int pos=start;
                        while(pos<glowDraft.length()) {
                            int next=glowDraft.offsetByCodePoints(pos,1);
                            if(711+tw(glowDraft.substring(start,next),14,false)>mx) break;
                            pos=next;
                        }
                        glowCursor=pos;glowSelectAll=false;
                    });
                    configButton(1036,270,102,36,"Apply",true);
                    configHit(1036,270,102,36,this::applyGlowNames);
                    configButton(1148,270,102,36,"Cancel",false);
                    configHit(1148,270,102,36,this::endGlowEdit);
                } else {
                    String names=UnsClient.STATS.textOption("glowNames",EntityGlow.DEFAULT_NAMES);
                    clipped(names.isBlank()?"No names":names,700,278,390,14,MUTED,false);
                    configButton(1140,270,110,36,"Edit names",false);
                    configHit(1140,270,110,36,()->{
                        glowDraft=UnsClient.STATS.textOption("glowNames",EntityGlow.DEFAULT_NAMES);
                        glowEditing=true;glowSelectAll=false;glowCursor=glowDraft.length();
                        minecraft.onTextInputFocusChange(this,true);
                    });
                }
                boolean exact=UnsClient.STATS.flag("glowExact",false);
                configToggle(336,"Exact name match","Match the whole name instead of any part.",exact,
                    ()->UnsClient.STATS.setFlag("glowExact",!exact));
                configColor(418,"Outline color","entityColor",0);
            }
            case 18 -> {
                configChoices(254,"Camera distance","Scroll to adjust while freelook is active.",new String[]{"2","4","6","8","12","16","20"},
                    UnsClient.STATS.option("freelookDistance",1,7),i->UnsClient.STATS.setOption("freelookDistance",i));
                configBox(336,70);
                txt("Toggle key",438,348,16,TEXT,true);
                txt("Optional key to turn freelook on or off.",438,374,13,MUTED,false);
                String key=freelookBinding?"Press a key":UnsClient.freelookKey.isUnbound()?"Not bound":
                    UnsClient.freelookKey.getTranslatedKeyMessage().getString();
                configButton(900,352,246,36,key,freelookBinding);
                configHit(900,352,246,36,()->freelookBinding=true);
                configButton(1156,352,94,36,"Clear",false);
                configHit(1156,352,94,36,()->setFreelookKey(InputConstants.UNKNOWN));
                configNote(418,"Camera controls","Move your mouse to look around while freelook is active.",
                    "Toggle again to restore your previous camera view.");
            }
            case 20 -> {
                configButton(1030,214,220,30,"Page "+(slayerConfigPage+1)+" / 6 >",false);
                configHit(1030,214,220,30,()->slayerConfigPage=(slayerConfigPage+1)%6);
                if(slayerConfigPage==0) {
                    slayerToggle(254,"hud","Slayer HUD","Show the active quest.");
                    slayerToggle(326,"bossBar","Boss bar","Show the tracked boss's health.");
                    slayerToggle(398,"bossGlow","Boss glow","Outline the tracked boss.");
                    slayerToggle(470,"miniGlow","Miniboss glow","Outline nearby Slayer minibosses.");
                    slayerToggle(542,"bossAlert","Boss alert","Show a title when the boss spawns.");
                    slayerToggle(614,"miniAlert","Miniboss alert","Show a title for nearby minibosses.");
                } else if(slayerConfigPage==1) {
                    slayerToggle(254,"attunement","Blaze attunement","Color the Demonlord by its attunement.");
                    slayerToggle(326,"holyIce","Holy Ice indicator","Show the Twinclaws warning.");
                    slayerToggle(398,"stake","Stake indicator","Show the Vampire vulnerability indicator.");
                    slayerToggle(470,"mania","Mania indicator","Show the Vampire Mania warning.");
                    slayerToggle(542,"miniName","Miniboss names","Include the miniboss name in alerts.");
                    slayerToggle(614,"firePillar","Fire pillar alert","Show nearby Demonlord pillar countdowns.");
                } else if(slayerConfigPage==2) {
                    slayerToggle(254,"timer","Slayer timer","Report kill times and save personal bests.");
                    slayerToggle(326,"callFail","Maddox on failure","Offer a clickable call after failure or cancellation.");
                    slayerToggle(398,"callKill","Maddox on kill","Offer a clickable call after a kill.");
                    slayerToggle(470,"hideMiniChat","Hide miniboss chat","Suppress miniboss spawn messages.");
                    slayerToggle(542,"hideShieldChat","Hide shield chat","Suppress Hellion Shield messages.");
                    slayerToggle(614,"beacons","Beacon markers","Mark nearby Voidgloom beacons.");
                } else if(slayerConfigPage==3) {
                    slayerToggle(254,"laser","Laser timer","Show the Voidgloom riding phase timer.");
                    slayerToggle(326,"rewards","Reward highlights","Highlight unclaimed Slayer rewards.");
                    slayerToggle(398,"muteSpider","Mute spider sounds","Mute selected Spider Slayer area sounds.");
                    slayerToggle(470,"muteWolf","Mute wolf sounds","Mute wolf sounds in the Park and Hub.");
                    slayerToggle(542,"muteBlaze","Mute blaze sounds","Mute selected Crimson Isle sounds.");
                    slayerToggle(614,"muteEnderman","Mute Enderman sounds","Mute Enderman sounds in the End.");
                } else if(slayerConfigPage==4) {
                    slayerToggle(254,"effigies","Effigy waypoints","Mark unbroken effigies in Stillgore Château.");
                    slayerToggle(326,"heal","Healing indicator","Warn when health is below the threshold.");
                    slayerToggle(398,"yang","Yang Glyph alert","Warn when the Voidgloom holds a beacon.");
                    slayerToggle(470,"nukekubi","Nukekubi highlights","Outline nearby Nukekubi heads.");
                    configChoices(542,"Healing threshold","Health in hearts.",new String[]{"1","2","3","4","5","6","7","8","9","10"},
                        UnsClient.STATS.option("slayerHealThreshold",3,10),i->UnsClient.STATS.setOption("slayerHealThreshold",i));
                } else {
                    configColor(254,"Slayer highlight color","slayerColor",1);
                }
            }
            case 21 -> {
                configChoices(254,"Display time","Seconds per notification.",new String[]{"1 sec","2 sec","3 sec","4 sec"},
                    UnsClient.STATS.option("dropDuration",1,4),i->UnsClient.STATS.setOption("dropDuration",i));
                configChoices(326,"Text size","Maximum size before fitting the screen.",new String[]{"100%","150%","200%","250%"},
                    UnsClient.STATS.option("dropSize",0,4),i->UnsClient.STATS.setOption("dropSize",i));
                boolean sound=UnsClient.STATS.flag("dropSound",true);
                configToggle(398,"Notification sound","Play a chime for each drop.",sound,()->UnsClient.STATS.setFlag("dropSound",!sound));
                configBox(470,70);
                txt("Preview",438,482,16,TEXT,true);
                txt("Enable alerts and preview after closing this window.",438,508,13,MUTED,false);
                configButton(1080,487,170,36,"Show preview",true);
                configHit(1080,487,170,36,()->{
                    UnsClient.STATS.setFlag("dropAlerts",true);DropAlerts.preview();closeConfig();
                });
            }
        }
        float footer=602+extra;
        rect(418,footer,852,1,LINE);
        txt("Changes are saved automatically",418,footer+26,13,DIM,false);
        if(index!=8) {
            configButton(1000,footer+16,140,38,"Reset options",false);
            configHit(1000,footer+16,140,38,()->resetConfig(index));
        }
        configButton(1150,footer+16,120,38,"Done",true);
        configHit(1150,footer+16,120,38,this::closeConfig);
    }
    private void closeConfig() {
        endGlowEdit();autoConfig=false;autoBinding=false;freelookBinding=false;miningConfig=-1;shareConfirm=false;
    }
    private void endGlowEdit() {
        if(glowEditing) minecraft.onTextInputFocusChange(this,false);
        glowEditing=false;glowSelectAll=false;
    }
    private int glowVisibleStart() {
        int start=glowCursor;
        while(start>0) {
            int prev=glowDraft.offsetByCodePoints(start,-1);
            if(tw(glowDraft.substring(prev,glowCursor),14,false)>300) break;
            start=prev;
        }
        return start;
    }
    private void insertGlow(String text) {
        if(glowSelectAll) {glowDraft="";glowCursor=0;glowSelectAll=false;}
        int room=256-glowDraft.length();
        if(text.length()>room) text=text.substring(0,room);
        glowDraft=glowDraft.substring(0,glowCursor)+text+glowDraft.substring(glowCursor);
        glowCursor+=text.length();
    }
    private void applyGlowNames() {
        UnsClient.STATS.setTextOption("glowNames",glowDraft.strip());endGlowEdit();
    }
    private void setFreelookKey(InputConstants.Key key) {
        UnsClient.freelookKey.setKey(key);KeyMapping.resetMapping();minecraft.options.save();freelookBinding=false;
    }
    private void configBox(float y,float height) { border(418,y,852,height,11,BORDER); }
    private void slayerToggle(float y,String key,String label,String detail) {
        boolean fallback=!Set.of("miniName","callKill","hideMiniChat","hideShieldChat","muteSpider","muteWolf","muteBlaze","muteEnderman").contains(key);
        boolean value=UnsClient.STATS.flag("slayer."+key,fallback);
        configToggle(y,label,detail,value,()->UnsClient.STATS.setFlag("slayer."+key,!value));
    }
    private void changeAbilityVolume(int direction) {
        int value=UnsClient.STATS.option("abilityVolume",2,12);
        UnsClient.STATS.setOption("abilityVolume",Math.max(0,Math.min(11,value+direction)));
        AbilityReady.playSound(UnsClient.STATS.option("abilitySound",2,AbilityReady.SOUNDS.length));
    }
    private void changeAbilitySound(int index) {
        int sound=Math.floorMod(index,AbilityReady.SOUNDS.length);
        UnsClient.STATS.setOption("abilitySound",sound);
        AbilityReady.playSound(sound);
    }
    private void configButton(float x,float y,float w,float h,String label,boolean selected) {
        boolean hover=mx>=x && mx<x+w && my>=y && my<y+h;
        round(x,y,w,h,8,selected?ACCENT:hover?SELECT:BORDER);
        if(!selected) round(x+1,y+1,w-2,h-2,7,hover?SELECT:CARD);
        clipped(label,x+(w-tw(label,14,true))/2,y+(h-18)/2,w-12,14,selected?SIDE:TEXT,true);
    }
    private void configToggle(float y,String label,String detail,boolean value,Runnable action) {
        configBox(y,70);
        txt(label,438,y+12,16,TEXT,true);txt(detail,438,y+38,13,MUTED,false);
        drawSwitch(1200,y+23,value?1:0,0);
        configHit(418,y,852,70,action);
    }
    private void configChoices(float y,String label,String detail,String[] choices,int selected,
                               java.util.function.IntConsumer change) {
        configBox(y,70);
        txt(label,438,y+12,16,TEXT,true);txt(detail,438,y+38,13,MUTED,false);
        float width=0;
        for(String choice:choices) width+=Math.max(62,tw(choice,13,true)+22)+5;
        float x=1250-width;
        for(int i=0;i<choices.length;i++) {
            int choice=i;float w=Math.max(62,tw(choices[i],13,true)+22);
            round(x,y+17,w,36,8,i==selected?SELECT:BORDER);
            if(i!=selected) round(x+1,y+18,w-2,34,7,CARD);
            txt(choices[i],x+(w-tw(choices[i],13,true))/2,y+25,13,i==selected?ACCENT:MUTED,true);
            configHit(x,y+17,w,36,()->change.accept(choice));x+=w+5;
        }
    }
    private void configColor(float y,String label,String key,int fallback) {
        String[] names={"Mint","Amber","Red","Violet","Cyan","Lime","White","Pink"};
        int selected=UnsClient.STATS.option(key,fallback,VisualFeatures.PALETTE.length);
        configBox(y,70);
        txt(label,438,y+12,16,TEXT,true);txt(names[selected],438,y+38,13,MUTED,false);
        for(int i=0;i<VisualFeatures.PALETTE.length;i++) {
            int choice=i;float x=925+i*40;
            round(x,y+17,32,36,8,i==selected?TEXT:BORDER);
            round(x+3,y+20,26,30,6,VisualFeatures.PALETTE[i]);
            configHit(x,y+17,32,36,()->UnsClient.STATS.setOption(key,choice));
        }
    }
    private void configNote(float y,String title,String detail,String extra) {
        configBox(y,84);
        txt(title,438,y+10,16,TEXT,true);
        txt(detail,438,y+34,14,MUTED,false);
        clipped(extra,438,y+56,800,13,DIM,false);
    }
    private void resetConfig(int index) {
        switch(index) {
            case 3 -> {UnsClient.STATS.setEmissariesOnlyDone(false);UnsClient.STATS.setFlag("emissaryClosest",false);}
            case 9 -> UnsClient.STATS.setClickRate(10);
            case 10 -> UnsClient.STATS.setFlag("blockWrong",true);
            case 12 -> UnsClient.STATS.setOption("ghostColor",0);
            case 13 -> {UnsClient.STATS.setOption("healthColor",2);UnsClient.STATS.setOption("manaColor",4);}
            case 15 -> UnsClient.STATS.setFlag("thirdPersonItem",false);
            case 16 -> {
                UnsClient.STATS.setOption("abilityColor",1);
                UnsClient.STATS.setOption("abilityDuration",1);
                UnsClient.STATS.setOption("abilitySize",1);
                UnsClient.STATS.setOption("abilitySound",2);
                UnsClient.STATS.setOption("abilityVolume",2);
                UnsClient.STATS.setFlag("abilityChat",true);
            }
            case 17 -> {
                endGlowEdit();UnsClient.STATS.setTextOption("glowNames",EntityGlow.DEFAULT_NAMES);
                UnsClient.STATS.setFlag("glowExact",false);UnsClient.STATS.setOption("entityColor",0);
            }
            case 18 -> UnsClient.STATS.setOption("freelookDistance",1);
        }
    }
    private void setCpsAt(double x) {
        UnsClient.STATS.setClickRate(1+(int)Math.round(9*Math.max(0,Math.min(1,(x-446)/800))));
    }
    private void setAutoKey(InputConstants.Key key) {
        UnsClient.autoClickKey.setKey(key);
        KeyMapping.resetMapping(); minecraft.options.save(); autoBinding=false;
    }
    private float settings() {
        txt("Client settings",244,88,24,TEXT,true);
        txt("Configure your interface and HUD",244,121,15,MUTED,false);
        if(matches("GUI Open GUI Keybind")) {
            panel(244,160,600,176);
            txt("GUI keybind",264,178,18,TEXT,true);
            txt("Open the Uns dashboard from the game.",264,207,14,MUTED,false);
            String key=binding?"Press a key":UnsClient.openKey.isUnbound()?"NOT BOUND":UnsClient.openKey.getTranslatedKeyMessage().getString();
            float bw=Math.min(250,Math.max(140,tw(key,14,true)+24));
            round(264,247,bw,36,8,BORDER); round(265,248,bw-2,34,7,CARD);
            txt(key,276,256,14,binding?ACCENT:TEXT,true);
            hit(264,247,bw,36,()->{binding=true;bindNotice="";focusSearch(false);});
            if(!UnsClient.openKey.isUnbound()) {
                float x=276+bw;
                round(x,247,68,36,8,BORDER); round(x+1,248,66,34,7,CARD);
                txt("Clear",x+13,256,14,MUTED,false);
                hit(x,247,68,36,()->{
                    UnsClient.openKey.setKey(InputConstants.UNKNOWN);
                    KeyMapping.resetMapping(); minecraft.options.save(); binding=false;bindNotice="Keybind cleared.";
                });
            }
            txt(bindNotice.isEmpty()?"Press Backspace to clear a binding.":bindNotice,264,296,13,DIM,false);
        }
        if(matches("HUD positions Commission Powder Minimap layout")) {
            panel(856,160,616,176);
            txt("HUD layout",876,178,18,TEXT,true);
            txt("Preview and drag the HUD panels into place.",876,207,14,MUTED,false);
            round(876,247,170,36,8,BORDER);round(877,248,168,34,7,CARD);
            txt("Open editor",894,256,14,ACCENT,true);
            hit(876,247,170,36,this::openHudEditor);
        }
        return 420;
    }
    private float webhooks() {
        panel(244,88,1228,110);
        txt("Webhooks",264,105,20,TEXT,true);
        txt("Coming soon",264,143,15,MUTED,false);
        return h-8;
    }
    private boolean matches(String s) { return query.isBlank() || s.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)); }
    private static int blend(int a,int b) {
        return 0xff000000 | (((((a>>16)&255)*3+((b>>16)&255))/4)<<16)
            | (((((a>>8)&255)*3+((b>>8)&255))/4)<<8) | (((a&255)*3+(b&255))/4);
    }
    private static int interpolate(int a,int b,float t) {
        t=Math.max(0,Math.min(1,t));
        int r=Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
        int g=Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int bl=Math.round((a&255)*(1-t)+(b&255)*t);
        return 0xff000000|(r<<16)|(g<<8)|bl;
    }
    private static String duration(long seconds) {
        long hours=seconds/3600, minutes=(seconds%3600)/60;
        if(hours>0) return hours+"h "+minutes+"m";
        if(minutes>0) return minutes+"m";
        return seconds+"s";
    }
    private static String shortDuration(long seconds) {
        return seconds>=3600?String.format(Locale.ROOT,"%.1fh",seconds/3600.0):seconds>=60?(seconds/60)+"m":seconds+"s";
    }
    private void line(float x,float y,float x2,float y2,int thickness,int color) {
        g.line(x,y,x2,y2,thickness,color);
    }
    private void ring(float cx,float cy,float r,int color) {
        g.arc(cx,cy,r,Math.max(0,r-1.3f),0,360,color);
    }
    private void icon(String kind,float x,float y,float s,int c) {
        g.pose().pushMatrix(); g.pose().translate(x,y); g.pose().scale(s/20,s/20);
        switch(kind) {
            case "logo" -> {
                for(int i=0;i<40;i++) {
                    double a=i*Math.PI/20,b=(i+1)*Math.PI/20;
                    float ax=(float)Math.cos(a)*10,ay=(float)Math.sin(a)*5;
                    float bx=(float)Math.cos(b)*10,by=(float)Math.sin(b)*5;
                    line(10+ax*.8f-ay*.6f,10+ax*.6f+ay*.8f,
                        10+bx*.8f-by*.6f,10+bx*.6f+by*.8f,1,MUTED);
                }
                round(7,7,6,6,3,ACCENT);
            }
            case "user" -> { ring(10,6,4,c); line(3,18,5,14,2,c); line(5,14,15,14,2,c); line(15,14,17,18,2,c); }
            case "grid","hud" -> { for(int a=2;a<=11;a+=9) for(int b=2;b<=11;b+=9) {rect(a,b,6,1,c);rect(a,b+5,6,1,c);rect(a,b,1,6,c);rect(a+5,b,1,6,c);} }
            case "globe" -> {
                ring(10,10,8,c);line(2,10,18,10,1,c);
                g.pose().pushMatrix();g.pose().translate(10,10);g.pose().scale(.48f,1);
                ring(0,0,8,c);g.pose().popMatrix();
            }
            case "gear" -> {ring(10,10,6,c);ring(10,10,3,c);for(int i=0;i<8;i++){double a=i*Math.PI/4;line(10+(float)Math.cos(a)*6,10+(float)Math.sin(a)*6,10+(float)Math.cos(a)*9,10+(float)Math.sin(a)*9,2,c);}}
            case "search" -> {ring(8,8,5,c);line(12,12,18,18,2,c);}
            case "power" -> {ring(10,11,7,c);rect(8,2,5,5,CARD);line(10,2,10,10,2,c);}
            case "cube" -> {line(10,2,18,6,1,c);line(18,6,18,14,1,c);line(18,14,10,18,1,c);line(10,18,2,14,1,c);line(2,14,2,6,1,c);line(2,6,10,2,1,c);line(2,6,10,10,1,c);line(10,10,18,6,1,c);line(10,10,10,18,1,c);}
            case "up" -> {line(10,17,10,3,2,c);line(4,9,10,3,2,c);line(10,3,16,9,2,c);}
            case "flag" -> {line(4,18,4,3,2,c);line(4,4,16,4,1,c);line(16,4,13,9,1,c);line(13,9,4,9,1,c);}
            case "warning" -> {line(10,2,19,17,1,c);line(19,17,1,17,1,c);line(1,17,10,2,1,c);line(10,7,10,12,2,c);rect(10,14,2,2,c);}
            case "pin" -> {ring(10,7,5,c);line(5,10,10,18,1,c);line(10,18,15,10,1,c);}
        }
        g.pose().popMatrix();
    }
    private void avatar(float x,float y,float size) {
        g.gradientRound(x,y,size,size,16,0xffa997ff,0xff484074);
        if(minecraft.player!=null) return;
        round(x+size*.19f,y+size*.60f,size*.62f,size*.30f,size*.15f,0xffa0e1d3);
        round(x+size*.32f,y+size*.19f,size*.36f,size*.39f,size*.18f,0xffe3f0eb);
    }
    private void tooltip(String s,float x,float y) {
        round(x,y,tw(s,12,false)+16,24,5,0xff30474c); txt(s,x+8,y+4,12,TEXT,false);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(freelookBinding) {
            setFreelookKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;
        }
        if(autoBinding) {
            setAutoKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event,doubleClick);
        double x=(event.x()-panelX)/scale+ORIGIN,y=(event.y()-panelY)/scale;
        if(autoConfig && x>=434 && x<=1258 && y>=390 && y<=430) {
            draggingCps=true;setCpsAt(x);return true;
        }
        for(int i=hits.size()-1;i>=0;i--) {
            Hit hit=hits.get(i);
            if(hit.contains(x,y)) {
                boolean searchBox=(page==Page.MODULES || page==Page.SETTINGS) && x>=1209 && x<1472 && y>=8 && y<40;
                if(!searchBox) focusSearch(false);
                binding=false;
                hit.action.run(); return true;
            }
        }
        focusSearch(false); binding=false;
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(draggingCps) {setCpsAt((event.x()-panelX)/scale+ORIGIN);return true;}
        return super.mouseDragged(event,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(draggingCps) {draggingCps=false;UnsClient.STATS.save();return true;}
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(autoConfig || miningConfig>=0) return true;
        float localX=(float)(x-panelX)/scale+ORIGIN, localY=(float)(y-panelY)/scale;
        if(page==Page.PROFILE && localX>=410 && localX<=727 && localY+scroll>=604 && localY+scroll<754) {
            int max=Math.max(0,UnsClient.STATS.locations().size()-6);
            if(vertical!=0) placeScroll=Math.max(0,Math.min(max,placeScroll+(vertical>0?-1:1)));
            return true;
        }
        if(localX>=220 && localX<=1488 && localY>=65 && localY<=800) {
            targetScroll=Math.max(0,Math.min(maxScroll,targetScroll-(float)vertical*64)); return true;
        }
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if(freelookBinding) {
            if(event.key()==InputConstants.KEY_ESCAPE) freelookBinding=false;
            else {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setFreelookKey(key);
            }
            return true;
        }
        if(glowEditing) {
            if(event.key()==InputConstants.KEY_ESCAPE) {endGlowEdit();return true;}
            if(event.key()==InputConstants.KEY_RETURN) {
                applyGlowNames();UnsClient.STATS.save();configRevision++;return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_A) {glowSelectAll=true;return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_C) {
                if(glowSelectAll) minecraft.keyboardHandler.setClipboard(glowDraft);return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_V) {
                String paste=minecraft.keyboardHandler.getClipboard().replaceAll("[\\p{Cntrl}]", "");
                insertGlow(paste);return true;
            }
            int key=event.key();
            if(key==InputConstants.KEY_LEFT || key==InputConstants.KEY_RIGHT
                || key==InputConstants.KEY_HOME || key==InputConstants.KEY_END) {
                if(key==InputConstants.KEY_HOME) glowCursor=0;
                else if(key==InputConstants.KEY_END) glowCursor=glowDraft.length();
                else if(key==InputConstants.KEY_LEFT) glowCursor=glowSelectAll?0:
                    glowCursor>0?glowDraft.offsetByCodePoints(glowCursor,-1):0;
                else glowCursor=glowSelectAll?glowDraft.length():
                    glowCursor<glowDraft.length()?glowDraft.offsetByCodePoints(glowCursor,1):glowDraft.length();
                glowSelectAll=false;return true;
            }
            if(key==InputConstants.KEY_BACKSPACE || key==InputConstants.KEY_DELETE) {
                if(glowSelectAll) {glowDraft="";glowCursor=0;glowSelectAll=false;}
                else if(key==InputConstants.KEY_BACKSPACE && glowCursor>0) {
                    int prev=glowDraft.offsetByCodePoints(glowCursor,-1);
                    glowDraft=glowDraft.substring(0,prev)+glowDraft.substring(glowCursor);glowCursor=prev;
                } else if(key==InputConstants.KEY_DELETE && glowCursor<glowDraft.length()) {
                    int next=glowDraft.offsetByCodePoints(glowCursor,1);
                    glowDraft=glowDraft.substring(0,glowCursor)+glowDraft.substring(next);
                }
                return true;
            }
            return true;
        }
        if(autoBinding) {
            if(event.key()==InputConstants.KEY_ESCAPE) autoBinding=false;
            else {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ? InputConstants.UNKNOWN : InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setAutoKey(key);
            }
            return true;
        }
        if(autoConfig) {
            if(event.key()==InputConstants.KEY_ESCAPE) autoConfig=false;
            return true;
        }
        if(miningConfig>=0) {
            if(event.key()==InputConstants.KEY_ESCAPE) closeConfig();
            return true;
        }
        if(binding) {
            binding=false;
            if(event.key()!=InputConstants.KEY_ESCAPE) {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ? InputConstants.UNKNOWN : InputConstants.getKey(event);
                if(key!=InputConstants.UNKNOWN && minecraft.options.keyFullscreen.matches(key)) {
                    bindNotice="That key controls fullscreen. Choose another key.";
                    return true;
                }
                bindNotice="";
                UnsClient.openKey.setKey(key);
                KeyMapping.resetMapping(); minecraft.options.save();
            }
            return true;
        }
        if(searchFocus) {
            if(event.key()==InputConstants.KEY_ESCAPE || event.key()==InputConstants.KEY_RETURN) {focusSearch(false);return true;}
            if(event.key()==InputConstants.KEY_BACKSPACE && !query.isEmpty()) {
                query=selectAll?"":query.substring(0,query.offsetByCodePoints(query.length(),-1));
                selectAll=false; scroll=0; targetScroll=0; return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_A) {selectAll=true;return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_V) {
                String paste=minecraft.keyboardHandler.getClipboard().replaceAll("[\\p{Cntrl}]", "");
                query=((selectAll?"":query)+paste);
                if(query.length()>80) query=query.substring(0,80);
                selectAll=false;scroll=0;targetScroll=0;return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_C) {
                minecraft.keyboardHandler.setClipboard(query);return true;
            }
            return true;
        }
        return super.keyPressed(event);
    }
    @Override public boolean charTyped(CharacterEvent event) {
        if(glowEditing && !Character.isISOControl(event.codepoint())) {
            insertGlow(event.codepointAsString());
            return true;
        }
        if(searchFocus && query.length()<80 && !Character.isISOControl(event.codepoint())) {
            if(selectAll) query="";
            selectAll=false; query+=event.codepointAsString(); scroll=0; targetScroll=0; return true;
        }
        return super.charTyped(event);
    }
    @Override public void removed() { endGlowEdit();focusSearch(false); surface.close(); lastSignature=""; lastDraw=0; super.removed(); }
}





