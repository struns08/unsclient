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

/**
 * The Uns dashboard. Everything is painted by the CPU canvas into one texture that is sized to the
 * current GUI scale, so text stays sharp. Layout is responsive: the virtual window grows or shrinks
 * with the available space instead of being scaled as a fixed picture.
 */
public final class UnsScreen extends Screen {
    private static final float MIN_W=900,MIN_H=640,MAX_W=1320,MAX_H=820,SIDE_W=212;
    private enum Page { PROFILE, MODULES, WEBHOOKS, SETTINGS }
    private static final String[] PAGE_TITLES={"Profile","Modules","Webhooks","Settings"};
    private static final String[] PAGE_SUBTITLES={"Your overview and activity","Manage modules","Discord and integrations","Client settings"};
    private static final String[] PAGE_ICONS={"user","grid","globe","gear"};
    private static final int[] PLACE_COLORS={0xff53cbb7,0xfff4b663,0xffdf8067,0xff81a8d2,0xffa8bf79,0xffb995cb};

    private Page page=UnsClient.STATS.flag("rememberPage",true)
        ?Page.values()[UnsClient.STATS.option("lastPage",0,Page.values().length)]:Page.PROFILE;
    private final SmoothCanvas g=new SmoothCanvas();
    private final Ui ui=new Ui(g);
    private final DashboardTexture surface=new DashboardTexture();
    private float W=MAX_W,H=MAX_H,scale=1;
    private int panelX,panelY,panelWidth,panelHeight;
    private float scroll,targetScroll,maxScroll,dScroll,dTarget,dMax;
    private long pageStarted=System.nanoTime(),openedAt=pageStarted,animationUntil=pageStarted+300_000_000L,lastDraw;
    private String lastSignature="";
    private boolean wasAnimating;
    private double mx=-1000,my=-1000;
    private int revision;
    private boolean forceRedraw;

    // Input state.
    private boolean searchFocus,selectAll,binding,autoBinding,freelookBinding,glowEditing,glowSelectAll;
    private String query="",bindNotice="",glowDraft="";
    private int glowCursor,placeScroll,slayerConfigPage,dialog=-1;
    private long hudResetArmedUntil;
    private boolean searchClicked,boxed;

    // Geometry recorded while drawing, used by later input handling.
    private final float[] groupY=new float[7];
    private float[] placeRect=new float[4],chartRect=new float[4];
    private final List<Face> faces=new ArrayList<>();
    private record Face(float x,float y,float size,float top,float bottom) {}
    private record Row(float h,String keys,RowDraw draw) {}
    private interface RowDraw { void draw(float x,float y,float w,float h); }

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

    public UnsScreen() { super(Component.literal("Uns")); Arrays.fill(groupY,-1); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
        // The dashboard supplies its own overlay over the live world.
    }

    // =====================================================================================
    // Frame
    // =====================================================================================
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
        if(width<=0 || height<=0) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",0,Ui.THEMES.length));
        // Pick a virtual window size from the GUI size so text is readable at every GUI scale.
        float mul=switch(UnsClient.STATS.option("uiScale",1,3)) { case 0 -> .86f; case 2 -> 1.2f; default -> 1f; };
        float s=Math.min(.62f*mul,Math.min(width*.95f/MIN_W,height*.93f/MIN_H));
        panelWidth=Math.max(1,Math.round(Math.min(MAX_W,width*.95f/s)*s));
        panelHeight=Math.max(1,Math.round(Math.min(MAX_H,height*.93f/s)*s));
        W=panelWidth/s;H=panelHeight/s;scale=s;
        panelX=(width-panelWidth)/2;panelY=(height-panelHeight)/2;
        mx=(mouseX-panelX)/scale;my=(mouseY-panelY)/scale;
        long now=System.nanoTime();
        boolean motion=UnsClient.STATS.flag("uiAnimations",true);
        if(Math.abs(targetScroll-scroll)>0.15f) {
            scroll=motion?scroll+(targetScroll-scroll)*0.3f:targetScroll;
            animationUntil=Math.max(animationUntil,now+100_000_000L);
        } else scroll=targetScroll;
        if(Math.abs(dTarget-dScroll)>0.15f) {
            dScroll=motion?dScroll+(dTarget-dScroll)*0.3f:dTarget;
            animationUntil=Math.max(animationUntil,now+100_000_000L);
        } else dScroll=dTarget;
        ui.mx=mx;ui.my=my;

        StringBuilder sig=new StringBuilder(200);
        sig.append(page).append('|').append(query).append('|').append(width).append('x').append(height)
            .append('|').append(Math.round(scroll*4)).append('|').append(Math.round(dScroll*4))
            .append('|').append(ui.topHit()).append('|').append(revision).append('|').append(dialog)
            .append('|').append(binding).append(autoBinding).append(freelookBinding).append(bindNotice)
            .append('|').append(searchFocus).append(selectAll).append(glowEditing).append(glowSelectAll)
            .append(glowDraft).append(glowCursor).append('|').append(slayerConfigPage).append('|').append(placeScroll)
            .append('|').append(UnsClient.STATS.seconds).append('|').append(ui.drag!=null)
            .append('|').append(chartIndex()).append('|').append(hudResetArmedUntil>System.nanoTime())
            .append('|').append(forceRedraw).append('|').append(UnsClient.STATS.flag("uiAnimations",true));
        if(searchFocus || glowEditing) sig.append('|').append((now/530_000_000L)&1);
        long mask=0;
        for(int i=0;i<22;i++) if(moduleEnabled(i)) mask|=1L<<i;
        sig.append('|').append(mask);
        if(dialog==8) sig.append(CrystalSharing.status());
        String signature=sig.toString();

        float openT=motion?Math.min(1,(now-openedAt)/190_000_000f):1;
        float open=1-(float)Math.pow(1-openT,3);
        boolean opening=openT<1;
        boolean animating=now<animationUntil || opening;
        if((!signature.equals(lastSignature) || animating || wasAnimating || forceRedraw) && now-lastDraw>=22_000_000L) {
            int gs=Math.max(1,minecraft.getWindow().getGuiScale());
            int tw=panelWidth*gs,th=panelHeight*gs;
            if(tw>2400) {float k=2400f/tw;tw=Math.round(tw*k);th=Math.round(th*k);}
            surface.resize(tw,th);
            g.begin(surface.pixels(),surface.width(),surface.height(),tw/W);
            drawDashboard(now);
            g.end();
            surface.upload();
            lastSignature=signature;lastDraw=now;wasAnimating=animating || ui.busy;forceRedraw=false;
            if(ui.busy) animationUntil=Math.max(animationUntil,now+60_000_000L);
        }
        graphics.fill(0,0,width,height,((int)(0x70*open)<<24)|0x070914);
        int dw=Math.round(panelWidth*(.965f+.035f*open)),dh=Math.round(panelHeight*(.965f+.035f*open));
        surface.draw(graphics,panelX+(panelWidth-dw)/2,panelY+(panelHeight-dh)/2+Math.round((1-open)*6),dw,dh);
        if(!opening && dialog<0 && minecraft.player!=null) {
            for(Face f:faces) {
                if(f.y<f.top || f.y+f.size>f.bottom) continue;
                PlayerFaceExtractor.extractRenderState(graphics,minecraft.player.getSkin(),
                    panelX+Math.round(f.x*scale),panelY+Math.round(f.y*scale),Math.max(1,Math.round(f.size*scale)));
            }
        }
    }
    private int chartIndex() {
        if(page!=Page.PROFILE || dialog>=0 || chartRect[2]<=0) return -1;
        if(mx<chartRect[0] || mx>chartRect[0]+chartRect[2] || my<chartRect[1] || my>chartRect[1]+chartRect[3]) return -1;
        return Math.max(0,Math.min(29,(int)Math.round((mx-chartRect[0])*29/chartRect[2])));
    }

    private void drawDashboard(long now) {
        float elapsed=(now-lastDraw)/1_000_000_000f;
        float dt=elapsed>0.1f?0.025f:Math.max(0.016f,elapsed);
        ui.begin(dt,UnsClient.STATS.flag("uiAnimations",true));
        faces.clear();
        g.gradientRound(0,0,W,H,16,0xff0d1124,0xff080b18);
        sidebar();
        header();
        body(now);
        g.stroke(0,0,W,H,16,1,Ui.BORDER);
        if(dialog>=0) drawDialog();
    }

    // =====================================================================================
    // Shell: sidebar and header
    // =====================================================================================
    private void go(Page p) {
        page=p;scroll=0;targetScroll=0;maxScroll=0;query="";focusSearch(false);binding=false;bindNotice="";
        Arrays.fill(groupY,-1);placeScroll=0;
        UnsClient.STATS.setOption("lastPage",p.ordinal());UnsClient.STATS.save();
        pageStarted=System.nanoTime();animationUntil=pageStarted+300_000_000L;
    }
    private void focusSearch(boolean value) {
        if(searchFocus!=value) {
            searchFocus=value;
            if(!value) selectAll=false;
            minecraft.onTextInputFocusChange(this,value);
        }
    }
    private void openHudEditor() { minecraft.gui.setScreen(new HudEditorScreen(this)); }
    private String playerName() { return minecraft.player==null?"Player":minecraft.player.getName().getString(); }

    private void navItem(float y,String id,String icon,String label,boolean active,Runnable action) {
        float x=16,w=SIDE_W-16;
        float hv=ui.hover(id,x,y,w,38);
        if(active) {
            g.round(x,y,w,38,11,Ui.mix(Ui.SIDE,Ui.ACCENT,.17f));
            g.stroke(x,y,w,38,11,1,Ui.alpha(Ui.ACCENT,.28f));
            g.round(x-8,y+10,3,18,1.5f,Ui.ACCENT);
        } else if(hv>.01f) g.round(x,y,w,38,11,Ui.alpha(0xffffff,.05f*hv));
        ui.icon(icon,x+13,y+10,18,active?Ui.ACCENT:Ui.mix(Ui.MUTED,Ui.TEXT,hv));
        ui.text(label,x+42,y+(38-15*Ui.LH)/2,15,active?Ui.TEXT:Ui.mix(Ui.MUTED,Ui.TEXT,hv),active);
        ui.hit(x,y,w,38,action);
    }
    private void sidebar() {
        float sx=8,sy=8,sw=SIDE_W,sh=H-16;
        ui.card(sx,sy,sw,sh,14,Ui.SIDE,Ui.BORDER);
        ui.mark(24,24,38);
        ui.text("Uns",74,22,24,Ui.TEXT,true);
        ui.caps("Skyblock client",75,50,Ui.DIM);
        float y=84;
        g.fill(24,y-6,sw-32,1,Ui.BORDER);
        boolean compact=H<760;
        ui.caps("Main",26,y+4,Ui.DIM);y+=24;
        for(Page p:Page.values()) {
            if(p==Page.SETTINGS) continue;
            navItem(y,"nav"+p,PAGE_ICONS[p.ordinal()],PAGE_TITLES[p.ordinal()],page==p,()->go(p));
            y+=42;
            if(p==Page.MODULES && page==Page.MODULES) y=modulesSubnav(y,compact);
        }
        y+=6;
        ui.caps("Configuration",26,y+2,Ui.DIM);y+=22;
        navItem(y,"navSettings","gear","Settings",page==Page.SETTINGS,()->go(Page.SETTINGS));y+=42;
        y+=6;
        ui.caps("Options",26,y+2,Ui.DIM);y+=22;
        navItem(y,"navHud","hud","HUD editor",false,this::openHudEditor);
        // Player chip.
        float cy=sy+sh-62;
        ui.card(16,cy,sw-16,54,12,Ui.CARD,Ui.BORDER);
        g.round(24,cy+8,38,38,10,Ui.mix(Ui.CARD,Ui.ACCENT,.3f));
        if(minecraft.player==null) ui.icon("user",33,cy+17,20,Ui.TEXT);
        else faces.add(new Face(26,cy+10,34,ui.viewTop(),1e9f));
        ui.clipped(playerName(),72,cy+9,sw-84,14,Ui.TEXT,true);
        ui.clipped("Today "+duration(UnsClient.STATS.daily(LocalDate.now())),72,cy+29,sw-84,12,Ui.DIM,false);
    }
    private float modulesSubnav(float y,boolean compact) {
        float rowH=compact?26:30;
        int active=0;
        for(int i=0;i<MODULE_GROUPS.length;i++) if(groupY[i]>=0 && groupY[i]<=scroll+60) active=i;
        for(int i=0;i<MODULE_GROUPS.length;i++) {
            boolean shown=groupY[i]>=0;
            float hv=ui.hover("sub"+i,34,y,SIDE_W-34,rowH);
            boolean on=i==active && shown;
            if(on) g.round(36,y+2,SIDE_W-38,rowH-4,8,Ui.alpha(GROUP_TINT[i],.10f));
            ui.dot(48,y+rowH/2,on?3.4f:2.6f,on?GROUP_TINT[i]:Ui.alpha(GROUP_TINT[i],shown?.45f:.18f));
            ui.text(GROUP_NAMES[i],62,y+(rowH-13*Ui.LH)/2,13,on?Ui.TEXT:shown?Ui.mix(Ui.MUTED,Ui.TEXT,hv):Ui.DIM,on);
            final int group=i;
            if(shown) ui.hit(34,y,SIDE_W-34,rowH,()->targetScroll=Math.min(maxScroll,Math.max(0,groupY[group])));
            y+=rowH;
        }
        return y+2;
    }

    private void header() {
        float hx=SIDE_W+16,hy=8,hw=W-hx-8,hh=56;
        ui.card(hx,hy,hw,hh,14,Ui.PANEL,Ui.BORDER);
        int p=page.ordinal();
        float titleY=hy+(hh-22*Ui.LH)/2;
        ui.text(PAGE_TITLES[p],hx+22,titleY,22,Ui.TEXT,true);
        float after=hx+22+ui.width(PAGE_TITLES[p],22,true)+16;
        boolean searchable=page==Page.MODULES || page==Page.SETTINGS;
        float fw=Math.min(310,hw*.36f),fx=hx+hw-16-fw;
        float limit=searchable?fx-20:hx+hw-150;
        if(after+40<limit) {
            g.fill(after,hy+17,1,22,Ui.BORDER_HI);
            ui.clipped(PAGE_SUBTITLES[p],after+14,hy+(hh-14*Ui.LH)/2,limit-after-20,14,Ui.MUTED,false);
        }
        if(searchable) {
            float fy=hy+11,fh=34;
            float hv=ui.hover("search",fx,fy,fw,fh);
            g.round(fx,fy,fw,fh,10,Ui.FIELD);
            g.stroke(fx,fy,fw,fh,10,searchFocus?1.6f:1,searchFocus?Ui.ACCENT:Ui.mix(Ui.BORDER,Ui.BORDER_HI,hv));
            ui.icon("search",fx+12,fy+9,16,searchFocus?Ui.ACCENT:Ui.DIM);
            String hint=page==Page.MODULES?"Search modules...":"Search settings...";
            float tx=fx+38,tmax=fw-38-(query.isEmpty()?14:38);
            float ty=fy+(fh-13.5f*Ui.LH)/2;
            if(query.isEmpty()) ui.clipped(hint,tx,ty,tmax,13.5f,Ui.DIM,false);
            else {
                String shown=ui.fit(query,13.5f,false,tmax);
                if(selectAll && searchFocus) g.round(tx-2,ty-1,ui.width(shown,13.5f,false)+4,fh-14,4,Ui.alpha(Ui.ACCENT,.3f));
                ui.text(shown,tx,ty,13.5f,Ui.TEXT,false);
            }
            if(searchFocus && ((System.nanoTime()/530_000_000L)&1)==0) {
                float cx=tx+(query.isEmpty()?0:ui.width(ui.fit(query,13.5f,false,tmax),13.5f,false))+1;
                g.fill(cx,fy+9,1.4f,fh-18,Ui.ACCENT);
            }
            ui.hit(fx,fy,fw,fh,()->{searchClicked=true;focusSearch(true);});
            if(!query.isEmpty()) {
                float chv=ui.hover("clear",fx+fw-30,fy+6,22,22);
                g.round(fx+fw-30,fy+6,22,22,11,Ui.alpha(0xffffff,.08f*chv));
                ui.icon("close",fx+fw-26,fy+10,14,Ui.mix(Ui.DIM,Ui.TEXT,chv));
                ui.hit(fx+fw-30,fy+6,22,22,()->{query="";targetScroll=0;scroll=0;searchClicked=true;focusSearch(true);});
            }
        } else if(page==Page.WEBHOOKS) {
            float w=ui.capsWidth("Coming soon")+18;
            ui.chip(hx+hw-16-w,hy+17,"Coming soon",Ui.WARN);
        } else {
            float w=ui.capsWidth("Local profile")+18;
            ui.chip(hx+hw-16-w,hy+17,"Local profile",Ui.ACCENT2);
        }
    }

    // =====================================================================================
    // Body (scrolling content)
    // =====================================================================================
    private void body(long now) {
        float bx=SIDE_W+16,by=72,bw=W-bx-8,bh=H-by-8,pad=20;
        ui.card(bx,by,bw,bh,14,Ui.PANEL,Ui.BORDER);
        float progress=Math.min(1,Math.max(0,(now-pageStarted)/230_000_000f));
        float slide=ui.motion?(1-(float)Math.pow(1-progress,3))*14:0;
        if(progress<1) ui.busy=true;
        ui.viewport(bx+1,by+1,bw-2,bh-2);
        float ox=bx+pad,oy=by+pad-scroll+slide;
        ui.origin(ox,oy);
        float cw=bw-pad*2-6;
        float bottom=switch(page) {
            case PROFILE -> profile(cw);
            case MODULES -> modules(cw);
            case WEBHOOKS -> webhooks(cw);
            case SETTINGS -> settings(cw);
        };
        ui.endOrigin(ox,oy);
        ui.endViewport();
        maxScroll=Math.max(0,bottom+pad*2-bh);
        scroll=Math.min(scroll,maxScroll);targetScroll=Math.min(targetScroll,maxScroll);
        ui.scrollbar(bx+bw-9,by+10,bh-20,scroll,maxScroll);
    }

    // =====================================================================================
    // Profile
    // =====================================================================================
    private float profile(float w) {
        float y=0;
        // Hero.
        float heroH=148;
        g.gradientH(0,y,w,heroH,16,Ui.mix(Ui.CARD,Ui.ACCENT,.24f),Ui.mix(Ui.CARD,Ui.ACCENT2,.15f));
        ui.viewport(0,y,w,heroH);
        for(int i=0;i<4;i++) g.arc(w-96,y+heroH/2,50+i*34,49+i*34,0,360,Ui.alpha(0xffffff,.05f-i*.009f));
        ui.endViewport();
        g.stroke(0,y,w,heroH,16,1,Ui.alpha(Ui.ACCENT,.38f));
        g.round(26,y+26,96,96,24,Ui.mix(Ui.ACCENT,Ui.ACCENT2,.5f));
        g.gradientRound(26,y+26,96,96,24,Ui.ACCENT,Ui.ACCENT2);
        g.round(29,y+29,90,90,21,Ui.mix(Ui.CARD,0xff0a0d1b,.4f));
        if(minecraft.player==null) ui.icon("user",52,y+52,44,Ui.MUTED);
        else faces.add(new Face(ui.offX+35,ui.offY+y+35,72,ui.viewTop(),ui.viewBottom()));
        boolean actions=w>=760;
        float textX=146,textW=w-textX-(actions?210:24);
        ui.clipped("Welcome back, "+playerName()+"!",textX,y+30,textW,26,Ui.TEXT,true);
        ui.clipped("You've played "+duration(UnsClient.STATS.daily(LocalDate.now()))+" today.",textX,y+68,textW,15,Ui.MUTED,false);
        float cx=textX;
        cx+=ui.chip(cx,y+100,"Local",Ui.ACCENT)+8;
        g.round(cx,y+100,ui.width("Minecraft 26.3",12,false)+22,22,11,Ui.alpha(0xffffff,.05f));
        ui.text("Minecraft 26.3",cx+11,y+100+(22-12*Ui.LH)/2,12,Ui.MUTED,false);
        if(actions) {
            ui.button("heroModules",w-190,y+34,166,38,"Browse modules",Ui.Kind.PRIMARY,false,()->go(Page.MODULES));
            ui.button("heroHud",w-190,y+78,166,38,"HUD editor",Ui.Kind.SECONDARY,false,this::openHudEditor);
        }
        y+=heroH+14;

        // Stat tiles.
        String[] names={"Playtime","Client starts","Profit","EXP gained"};
        String[] values={duration(UnsClient.STATS.seconds),Long.toString(UnsClient.STATS.starts),"Soon!","Soon!"};
        String[] icons={"clock","power","cube","up"};
        int[] colors={Ui.ACCENT2,Ui.ACCENT,0xffdf8067,0xff81a8d2};
        int cols=w>=720?4:2;
        float tw=(w-12*(cols-1))/cols;
        for(int i=0;i<4;i++) {
            float x=(i%cols)*(tw+12),yy=y+(i/cols)*92;
            float hv=ui.hover("stat"+i,x,yy,tw,80);
            ui.card(x,yy,tw,80,14,Ui.mix(Ui.CARD,Ui.CARD_HI,hv*.6f),Ui.mix(Ui.BORDER,Ui.BORDER_HI,hv));
            ui.iconTile(x+16,yy+18,44,icons[i],colors[i],true);
            ui.text(names[i],x+72,yy+15,12.5f,Ui.MUTED,false);
            boolean soon=values[i].equals("Soon!");
            ui.clipped(values[i],x+72,yy+37,tw-84,soon?19:24,soon?Ui.DIM:Ui.TEXT,true);
        }
        y+=((4+cols-1)/cols)*92+4;

        // Activity.
        float cardH=270;
        ui.card(0,y,w,cardH,16,Ui.CARD,Ui.BORDER);
        ui.caps("Activity",22,y+20,Ui.ACCENT);
        ui.text("Daily playtime over the last 30 days",22,y+40,14,Ui.MUTED,false);
        long[] vals=new long[30];long peak=60,total=0,week=0;
        LocalDate today=LocalDate.now();
        for(int i=0;i<30;i++) {
            vals[i]=UnsClient.STATS.daily(today.minusDays(29-i));peak=Math.max(peak,vals[i]);total+=vals[i];
            if(i>=23) week+=vals[i];
        }
        float chipX=w-22;
        String c1="30 days: "+duration(total),c2="7 days: "+duration(week);
        if(w>=700) {
            float w1=ui.width(c1,12,true)+22,w2=ui.width(c2,12,true)+22;
            chipPill(chipX-w1,y+20,c1,Ui.ACCENT2);
            chipPill(chipX-w1-8-w2,y+20,c2,Ui.ACCENT);
        }
        float cx0=64,cw=w-cx0-28,cy0=y+86,ch=128;
        for(int i=0;i<3;i++) {
            float yy=cy0+i*ch/2;
            g.fill(cx0,yy,cw,1,Ui.alpha(0xffffff,i==2?.10f:.05f));
        }
        ui.right(shortDuration(peak),cx0-10,cy0-8,11,Ui.DIM,false);
        ui.right(shortDuration(peak/2),cx0-10,cy0+ch/2-8,11,Ui.DIM,false);
        ui.right("0",cx0-10,cy0+ch-8,11,Ui.DIM,false);
        float[] xs=new float[30],ys=new float[30];
        for(int i=0;i<30;i++) {
            xs[i]=cx0+cw*i/29f;
            ys[i]=cy0+ch-(float)(ch*vals[i]/(double)peak);
        }
        g.areaChart(xs,ys,cy0+ch,Ui.ACCENT,2.2f);
        DateTimeFormatter df=DateTimeFormatter.ofPattern("MMM d",Locale.ENGLISH);
        ui.text(today.minusDays(29).format(df),cx0,cy0+ch+12,11,Ui.DIM,false);
        ui.center(today.minusDays(15).format(df),cx0+cw/2,cy0+ch+12,11,Ui.DIM,false);
        ui.right(today.format(df),cx0+cw,cy0+ch+12,11,Ui.DIM,false);
        chartRect=new float[]{cx0+ui.offX,cy0-14+ui.offY,cw,ch+28};
        int hi=chartIndex();
        if(hi>=0 && !ui.blocked) {
            g.fill(xs[hi],cy0-6,1,ch+6,Ui.alpha(Ui.ACCENT,.4f));
            ui.dot(xs[hi],ys[hi],6,Ui.alpha(Ui.ACCENT,.3f));
            ui.dot(xs[hi],ys[hi],3.6f,0xfff4f2ff);
            String tip=today.minusDays(29-hi).format(DateTimeFormatter.ofPattern("EEE, MMM d",Locale.ENGLISH))+"  -  "+duration(vals[hi]);
            float tipW=ui.width(tip,12,true)+20;
            ui.tooltip(tip,Math.max(cx0,Math.min(xs[hi]-tipW/2,cx0+cw-tipW)),Math.max(y+8,ys[hi]-40));
        }
        y+=cardH+14;

        // Places and changelog.
        float placeW=w>=900?Math.max(460,w*.5f):w,logW=w>=900?w-placeW-14:w;
        float rowH=300;
        places(0,y,placeW,rowH);
        float lx=w>=900?placeW+14:0,ly=w>=900?y:y+rowH+14;
        changelog(lx,ly,logW,rowH);
        return (w>=900?y+rowH:ly+rowH)+4;
    }
    private void chipPill(float x,float y,String s,int color) {
        float w=ui.width(s,12,true)+22;
        g.round(x,y,w,24,12,Ui.mix(Ui.CARD,color,.14f));
        g.stroke(x,y,w,24,12,1,Ui.alpha(color,.32f));
        ui.text(s,x+11,y+(24-12*Ui.LH)/2,12,Ui.mix(color,Ui.TEXT,.35f),true);
    }
    private void places(float x,float y,float w,float h) {
        ui.card(x,y,w,h,16,Ui.CARD,Ui.BORDER);
        ui.caps("Time by place",x+22,y+20,Ui.ACCENT);
        ui.text("Your all-time location mix",x+22,y+40,14,Ui.MUTED,false);
        int sort=UnsClient.STATS.option("placeSort",0,3);
        String[] sorts={"Most","Least","A-Z"};
        float sw=ui.segmentedWidth(sorts,28,44);
        ui.segmented("placeSort",x+w-22-sw,y+16,28,sorts,sort,44,i->{
            placeScroll=0;UnsClient.STATS.setOption("placeSort",i);UnsClient.STATS.save();revision++;
        });
        var ranked=new ArrayList<>(UnsClient.STATS.locations().entrySet());
        ranked.sort(Map.Entry.<String,Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey));
        long total=ranked.stream().mapToLong(Map.Entry::getValue).sum();
        int count=ranked.size(),segments=Math.min(count,6);
        Map<String,Integer> colors=new HashMap<>();
        long[] values=new long[Math.max(1,segments)];
        for(int i=0;i<count;i++) {
            int ci=count>6?Math.min(i,5):i;
            colors.put(ranked.get(i).getKey(),PLACE_COLORS[ci]);
            values[ci]+=ranked.get(i).getValue();
        }
        float cx=x+26+74,cy=y+h/2+22;
        g.arc(cx,cy,74,54,0,360,Ui.alpha(0xffffff,.06f));
        double start=0;
        for(int i=0;i<segments;i++) {
            double end=total==0?start:start+values[i]/(double)total;
            float gap=segments>1?1.6f:0;
            float ext=(float)((end-start)*360)-gap;
            if(ext>0) g.arc(cx,cy,74,54,(float)(start*360)+gap/2,ext,PLACE_COLORS[i]);
            start=end;
        }
        String d=duration(total);
        ui.center("TOTAL",cx,cy-22,10,Ui.DIM,true);
        ui.center(d,cx,cy-6,17,Ui.TEXT,true);
        Comparator<Map.Entry<String,Long>> order=switch(sort) {
            case 1 -> Map.Entry.comparingByValue();
            case 2 -> Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER);
            default -> Map.Entry.<String,Long>comparingByValue().reversed();
        };
        ranked.sort(order.thenComparing(Map.Entry::getKey));
        float lx=x+26+148+30,right=x+w-34,ly=y+78;
        int visible=6;
        placeScroll=Math.max(0,Math.min(placeScroll,Math.max(0,count-visible)));
        placeRect=new float[]{lx-8+ui.offX,ly-6+ui.offY,right-lx+16,visible*32+8};
        if(count==0) {
            ui.text("No locations yet",lx,ly+10,14,Ui.MUTED,false);
            ui.text("Play on Hypixel SkyBlock to fill this in.",lx,ly+32,12,Ui.DIM,false);
        }
        for(int i=0;i<Math.min(visible,count);i++) {
            var entry=ranked.get(i+placeScroll);
            float yy=ly+i*32;
            float hv=ui.hover("place"+i,lx-8,yy,right-lx+16,30);
            if(hv>.01f) g.round(lx-8,yy,right-lx+16,30,8,Ui.alpha(0xffffff,.05f*hv));
            ui.dot(lx+3,yy+15,4,colors.get(entry.getKey()));
            String time=duration(entry.getValue());
            float tx=right-ui.width(time,12.5f,true);
            ui.clipped(entry.getKey(),lx+16,yy+(30-13*Ui.LH)/2,Math.max(12,tx-lx-26),13,Ui.MUTED,false);
            ui.text(time,tx,yy+(30-12.5f*Ui.LH)/2,12.5f,Ui.TEXT,true);
        }
        if(count>visible) {
            float track=visible*32-2,thumb=Math.max(18,track*visible/count);
            g.round(x+w-20,ly,3,track,1.5f,Ui.alpha(0xffffff,.06f));
            g.round(x+w-20,ly+(track-thumb)*placeScroll/(count-visible),3,thumb,1.5f,Ui.alpha(Ui.ACCENT,.6f));
        }
    }
    private void changelog(float x,float y,float w,float h) {
        ui.card(x,y,w,h,16,Ui.CARD,Ui.BORDER);
        ui.caps("Changelogs",x+22,y+20,Ui.ACCENT);
        ui.text("Latest client releases",x+22,y+40,14,Ui.MUTED,false);
        float cx=x+w/2,cy=y+h/2+14;
        ui.iconTile(cx-30,cy-62,60,"layers",Ui.ACCENT,true);
        float cw=ui.capsWidth("Coming soon")+18;
        ui.chip(cx-cw/2,cy+12,"Coming soon",Ui.ACCENT);
        ui.center("Release notes will appear here.",cx,cy+46,14,Ui.MUTED,false);
    }

    // =====================================================================================
    // Modules
    // =====================================================================================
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
    private static final String[] MODULE_ICONS={"clock","pin","flag","user","search","cube","hud","bolt","map","cursor",
        "wand","sparkle","eye","bar","star","user","bell","target","eye","flame","sword","gem"};
    private static final int[][] MODULE_GROUPS={{0,1},{2,3,4,5,6,7,8},{20},{9,15,18},{10},{11,12,13,14,17,19},{16,21}};
    private static final String[] GROUP_NAMES={"General","Mining","Combat","Utility","Experiments","Visuals","Notifications"};
    private static final int[] GROUP_TINT={0xffa997ff,0xff53cbb7,0xffdf8067,0xfff4b663,0xffd18be4,0xff81a8d2,0xffa8bf79};

    private boolean hasConfig(int i) {
        return i==3 || i==8 || i==9 || i==10 || i==12 || i==13 || i==15 || i==16 || i==17 || i==18 || i==20 || i==21;
    }
    private float modules(float w) {
        float gap=12,minCard=252;
        int cols=Math.max(1,(int)((w+gap)/(minCard+gap)));
        float cardW=(w-gap*(cols-1))/cols,cardH=138;
        float y=0;
        boolean any=false;
        Arrays.fill(groupY,-1);
        for(int group=0;group<MODULE_GROUPS.length;group++) {
            List<Integer> visible=new ArrayList<>();
            for(int index:MODULE_GROUPS[group])
                if(matches(MODULE_NAMES[index]+" "+MODULE_DESCRIPTIONS[index]+" "+GROUP_NAMES[group])) visible.add(index);
            if(visible.isEmpty()) continue;
            any=true;
            groupY[group]=y;
            int on=0;
            for(int i:visible) if(moduleEnabled(i)) on++;
            String title=GROUP_NAMES[group];
            ui.dot(5,y+14,4,GROUP_TINT[group]);
            ui.text(title,18,y+2,19,Ui.TEXT,true);
            float lx=18+ui.width(title,19,true)+14;
            String count=on+" of "+visible.size()+" on";
            float cwid=ui.width(count,12,false);
            g.fill(lx,y+13,Math.max(0,w-lx-cwid-14),1,Ui.BORDER);
            ui.right(count,w,y+6,12,on>0?Ui.mix(Ui.DIM,GROUP_TINT[group],.6f):Ui.DIM,false);
            y+=40;
            for(int n=0;n<visible.size();n++)
                moduleCard(visible.get(n),(n%cols)*(cardW+gap),y+(n/cols)*(cardH+gap),cardW,cardH,GROUP_TINT[group]);
            y+=((visible.size()+cols-1)/cols)*(cardH+gap)+14;
        }
        if(!any) {
            float cy=40;
            ui.iconTile(w/2-30,cy,60,"search",Ui.ACCENT,true);
            ui.center("No modules match \""+ui.fit(query,16,true,w-120)+"\"",w/2,cy+78,16,Ui.TEXT,true);
            ui.center("Try a different name or clear the search.",w/2,cy+104,13,Ui.MUTED,false);
            ui.button("clearSearch",w/2-60,cy+136,120,36,"Clear search",Ui.Kind.SECONDARY,false,()->{query="";scroll=0;targetScroll=0;});
            y=cy+190;
        }
        return y;
    }
    private void moduleCard(int index,float x,float y,float w,float h,int tint) {
        boolean on=moduleEnabled(index);
        float hv=ui.hover("mod"+index,x,y,w,h);
        float enabled=ui.anim("on"+index,on?1:0,12);
        g.round(x,y,w,h,14,Ui.mix(Ui.mix(Ui.CARD,tint,.04f*enabled),Ui.CARD_HI,hv));
        g.stroke(x,y,w,h,14,1,Ui.mix(Ui.mix(Ui.BORDER,tint,.42f*enabled),Ui.BORDER_HI,hv*.7f));
        if(enabled>.01f) g.round(x+18,y,Math.round(30*enabled),2.4f,1.2f,tint);
        ui.iconTile(x+14,y+16,36,MODULE_ICONS[index],tint,on);
        boolean cfg=hasConfig(index);
        ui.clipped(MODULE_NAMES[index],x+60,y+16+(36-15*Ui.LH)/2,w-60-14-(cfg?32:0),15,Ui.TEXT,true);
        ui.wrap(MODULE_DESCRIPTIONS[index],x+16,y+60,w-32,12.5f,Ui.MUTED,16.5f,2);
        float fy=y+h-14-22;
        ui.dot(x+20,fy+11,3.2f,on?Ui.OK:Ui.DIM);
        ui.text(on?"Enabled":"Disabled",x+30,fy+(22-12*Ui.LH)/2,12,on?Ui.mix(Ui.MUTED,Ui.OK,.5f):Ui.DIM,true);
        ui.switchVisual("mod"+index,x+w-16-40,fy,on);
        ui.hit(x,y,w,h,()->toggleModule(index));
        if(cfg) {
            float gx=x+w-14-26,gy=y+17;
            float gh=ui.hover("gear"+index,gx,gy,26,34);
            g.round(gx,gy,26,34,8,Ui.alpha(0xffffff,.07f*gh));
            ui.icon("gear",gx+4,gy+9,18,Ui.mix(Ui.DIM,Ui.TEXT,gh));
            ui.hit(gx-2,gy,30,34,()->openDialog(index));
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
        revision++;
        animationUntil=System.nanoTime()+250_000_000L;
        UnsClient.STATS.save();
    }

    // =====================================================================================
    // Webhooks
    // =====================================================================================
    private float webhooks(float w) {
        float h=300;
        ui.card(0,0,w,h,16,Ui.CARD,Ui.BORDER);
        float cx=w/2;
        for(int i=0;i<3;i++) g.arc(cx,96,44+i*26,43+i*26,0,360,Ui.alpha(Ui.ACCENT,.10f-i*.025f));
        ui.iconTile(cx-32,64,64,"globe",Ui.ACCENT,true);
        ui.center("Webhooks are coming soon",cx,168,20,Ui.TEXT,true);
        ui.center("Send Uns events to your own Discord channel.",cx,200,14,Ui.MUTED,false);
        float cw=ui.capsWidth("Not available yet")+18;
        ui.chip(cx-cw/2,236,"Not available yet",Ui.WARN);
        return h+4;
    }

    private boolean matches(String s) { return query.isBlank() || s.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT).strip()); }
    private static String duration(long seconds) {
        long hours=seconds/3600,minutes=(seconds%3600)/60;
        if(hours>0) return hours+"h "+minutes+"m";
        if(minutes>0) return minutes+"m";
        return seconds+"s";
    }
    private static String shortDuration(long seconds) {
        return seconds>=3600?String.format(Locale.ROOT,"%.1fh",seconds/3600.0):seconds>=60?(seconds/60)+"m":seconds+"s";
    }
    // =====================================================================================
    // Settings
    // =====================================================================================
    private record Section(String title,String icon,int color,List<Row> rows) {}
    private String idPrefix="s:";

    private float settings(float w) {
        idPrefix="s:";boxed=false;
        List<Section> all=List.of(
            new Section("Interface","palette",Ui.ACCENT,interfaceRows()),
            new Section("HUD","hud",Ui.ACCENT2,hudRows()),
            new Section("Waypoints","pin",Ui.OK,waypointRows()),
            new Section("About","info",Ui.MUTED,aboutRows()));
        List<Section> shown=new ArrayList<>();
        for(Section s:all) {
            List<Row> rows=new ArrayList<>();
            boolean titleMatch=matches(s.title);
            for(Row r:s.rows) if(titleMatch || matches(r.keys)) rows.add(r);
            if(!rows.isEmpty()) shown.add(new Section(s.title,s.icon,s.color,rows));
        }
        if(shown.isEmpty()) {
            ui.iconTile(w/2-30,40,60,"search",Ui.ACCENT,true);
            ui.center("No settings match \""+ui.fit(query,16,true,w-120)+"\"",w/2,118,16,Ui.TEXT,true);
            ui.button("clearSearch2",w/2-60,152,120,36,"Clear search",Ui.Kind.SECONDARY,false,()->{query="";scroll=0;targetScroll=0;});
            return 210;
        }
        boolean two=w>=900;
        float colW=two?(w-14)/2:w;
        float[] colY={0,0};
        for(Section s:shown) {
            int c=two&&colY[1]<colY[0]?1:0;
            float h=60;
            for(Row r:s.rows) h+=r.h;
            h+=10;
            drawSection(c*(colW+14),colY[c],colW,h,s);
            colY[c]+=h+14;
        }
        return Math.max(colY[0],colY[1]);
    }
    private void drawSection(float x,float y,float w,float h,Section s) {
        ui.card(x,y,w,h,16,Ui.CARD,Ui.BORDER);
        ui.iconTile(x+18,y+16,30,s.icon,s.color,true);
        ui.text(s.title,x+60,y+16+(30-17*Ui.LH)/2,17,Ui.TEXT,true);
        float ry=y+58;
        for(int i=0;i<s.rows.size();i++) {
            Row r=s.rows.get(i);
            if(i>0) g.fill(x+24,ry,w-48,1,Ui.alpha(0xffffff,.05f));
            r.draw.draw(x+8,ry,w-16,r.h);
            ry+=r.h;
        }
    }
    private List<Row> interfaceRows() {
        List<Row> rows=new ArrayList<>();
        String key=binding?"Press a key":UnsClient.openKey.isUnbound()?"Not bound":UnsClient.openKey.getTranslatedKeyMessage().getString();
        rows.add(keyRow("GUI keybind",bindNotice.isEmpty()?"Opens the dashboard in game.":bindNotice,key,binding,
            ()->{binding=true;bindNotice="";focusSearch(false);},
            !UnsClient.openKey.isUnbound()?()->{
                UnsClient.openKey.setKey(InputConstants.UNKNOWN);
                KeyMapping.resetMapping();minecraft.options.save();binding=false;bindNotice="Keybind cleared.";revision++;
            }:null));
        int theme=UnsClient.STATS.option("uiTheme",0,Ui.THEMES.length);
        rows.add(new Row(64,"accent theme color",(x,y,w,h)->{
            chrome("theme",x,y,w,h,false);
            ui.text("Accent theme",x+18,y+12,15,Ui.TEXT,true);
            ui.text(Ui.THEME_NAMES[theme],x+18,y+36,12.5f,Ui.MUTED,false);
            float sx=x+w-18-Ui.THEMES.length*38+10;
            for(int i=0;i<Ui.THEMES.length;i++) {
                float px=sx+i*38,py=y+(h-28)/2;
                float hv=ui.hover("theme"+i,px,py,28,28);
                g.gradientRound(px,py,28,28,14,Ui.THEMES[i][0],Ui.THEMES[i][1]);
                if(i==theme) g.stroke(px-4,py-4,36,36,18,2,Ui.TEXT);
                else if(hv>.01f) g.stroke(px-3,py-3,34,34,17,1.5f,Ui.alpha(0xffffff,.5f*hv));
                final int choice=i;
                ui.hit(px-3,py-3,34,34,act(()->UnsClient.STATS.setOption("uiTheme",choice)));
            }
        }));
        rows.add(choicesRow("Interface size","Scale the whole dashboard.",new String[]{"Compact","Default","Large"},
            UnsClient.STATS.option("uiScale",1,3),i->UnsClient.STATS.setOption("uiScale",i)));
        boolean anim=UnsClient.STATS.flag("uiAnimations",true);
        rows.add(toggleRow("Smooth animations","Fade, slide and hover transitions.",anim,()->UnsClient.STATS.setFlag("uiAnimations",!anim)));
        boolean remember=UnsClient.STATS.flag("rememberPage",true);
        rows.add(toggleRow("Remember last page","Reopen the dashboard where you left off.",remember,()->UnsClient.STATS.setFlag("rememberPage",!remember)));
        return rows;
    }
    private List<Row> hudRows() {
        List<Row> rows=new ArrayList<>();
        rows.add(actionRow("HUD layout","Preview and drag the HUD panels into place.","Open editor",true,this::openHudEditor));
        boolean snap=UnsClient.STATS.flag("hudSnap",true);
        rows.add(toggleRow("Snap to guides","Align panels to edges, center and each other.",snap,()->UnsClient.STATS.setFlag("hudSnap",!snap)));
        boolean armed=hudResetArmedUntil>System.nanoTime();
        rows.add(actionRow("Reset HUD positions",armed?"Click again to put every panel back.":"Put every panel back in its default spot.",
            armed?"Confirm":"Reset",false,()->{
                long now=System.nanoTime();
                if(hudResetArmedUntil>now) {UnsClient.STATS.resetHudPositions();hudResetArmedUntil=0;}
                else {hudResetArmedUntil=now+3_000_000_000L;animationUntil=Math.max(animationUntil,hudResetArmedUntil+50_000_000L);}
            }));
        return rows;
    }
    private List<Row> waypointRows() {
        List<Row> rows=new ArrayList<>();
        rows.add(stepSlider("waypointScale","Marker size","How large waypoint markers appear.",4,21,i->(50+5*i)+"%"));
        rows.add(stepSlider("waypointText","Label size","Name and distance text above markers.",5,21,i->(50+5*i)+"%"));
        rows.add(stepSlider("waypointOpacity","Opacity","How strongly markers are drawn.",12,17,i->(20+5*i)+"%"));
        boolean dist=UnsClient.STATS.flag("waypointDistance",true);
        rows.add(toggleRow("Show distance","Add the distance in blocks to each label.",dist,()->UnsClient.STATS.setFlag("waypointDistance",!dist)));
        boolean beam=UnsClient.STATS.flag("waypointBeam",true);
        rows.add(toggleRow("Show beam","Draw a thin beam above each marker.",beam,()->UnsClient.STATS.setFlag("waypointBeam",!beam)));
        boolean fade=UnsClient.STATS.flag("waypointFade",true);
        rows.add(toggleRow("Fade when close","Make markers see-through as you approach.",fade,()->UnsClient.STATS.setFlag("waypointFade",!fade)));
        return rows;
    }
    private List<Row> aboutRows() {
        List<Row> rows=new ArrayList<>();
        int on=0;
        for(int i=0;i<22;i++) if(moduleEnabled(i)) on++;
        rows.add(actionRow("Modules",on+" of 22 modules are turned on.","Manage",false,()->go(Page.MODULES)));
        rows.add(actionRow("Interface defaults","Reset theme, size and animation settings.","Reset",false,()->{
            UnsClient.STATS.setOption("uiTheme",0);UnsClient.STATS.setOption("uiScale",1);
            UnsClient.STATS.setFlag("uiAnimations",true);UnsClient.STATS.setFlag("rememberPage",true);
        }));
        rows.add(infoRow("Saving","Every change is saved automatically."));
        return rows;
    }
    private Row stepSlider(String key,String label,String detail,int fallback,int steps,java.util.function.IntFunction<String> format) {
        int cur=UnsClient.STATS.option(key,fallback,steps);
        return sliderRow(label,detail,format.apply(cur),cur/(float)(steps-1),t->{
            int i=Math.round(t*(steps-1));
            if(i!=UnsClient.STATS.option(key,fallback,steps)) {UnsClient.STATS.setOption(key,i);revision++;}
        });
    }

    // =====================================================================================
    // Row components shared by settings and dialogs
    // =====================================================================================
    private Runnable act(Runnable r) {
        return ()->{r.run();UnsClient.STATS.save();revision++;animationUntil=System.nanoTime()+200_000_000L;};
    }
    private float chrome(String id,float x,float y,float w,float h,boolean clickable) {
        float hv=clickable?ui.hover(id,x,y,w,h):0;
        if(boxed) ui.card(x,y,w,h,12,Ui.mix(Ui.CARD,Ui.CARD_HI,hv*.7f),Ui.mix(Ui.BORDER,Ui.BORDER_HI,hv));
        else if(hv>.01f) g.round(x,y,w,h,10,Ui.alpha(0xffffff,.035f*hv));
        return hv;
    }
    private Row toggleRow(String label,String detail,boolean value,Runnable toggle) {
        return new Row(64,label+" "+detail,(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,true);
            ui.clipped(label,x+18,y+12,w-36-64,15,Ui.TEXT,true);
            ui.clipped(detail,x+18,y+36,w-36-64,12.5f,Ui.MUTED,false);
            ui.switchVisual(id,x+w-18-40,y+(h-22)/2,value);
            ui.hit(x,y,w,h,act(toggle));
        });
    }
    private Row choicesRow(String label,String detail,String[] choices,int selected,java.util.function.IntConsumer change) {
        return new Row(64,label+" "+detail,(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,false);
            float minW=40,cw=ui.segmentedWidth(choices,32,minW);
            if(cw>w-36-150) {minW=30;cw=ui.segmentedWidth(choices,32,minW);}
            float labelW=Math.max(60,w-36-cw-16);
            ui.clipped(label,x+18,y+12,labelW,15,Ui.TEXT,true);
            ui.clipped(detail,x+18,y+36,labelW,12.5f,Ui.MUTED,false);
            ui.segmented(id,x+w-18-cw,y+(h-32)/2,32,choices,selected,minW,i->act(()->change.accept(i)).run());
        });
    }
    private Row colorRow(String label,String key,int fallback) {
        String[] names={"Mint","Amber","Red","Violet","Cyan","Lime","White","Pink"};
        int n=VisualFeatures.PALETTE.length;
        int sel=UnsClient.STATS.option(key,fallback,n);
        return new Row(64,label+" color",(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,false);
            ui.text(label,x+18,y+12,15,Ui.TEXT,true);
            ui.text(sel<names.length?names[sel]:"Custom",x+18,y+36,12.5f,Ui.MUTED,false);
            float start=x+w-18-n*34+8;
            for(int i=0;i<n;i++) {
                float px=start+i*34,py=y+(h-26)/2;
                float hv=ui.hover(id+i,px,py,26,26);
                g.round(px,py,26,26,13,VisualFeatures.PALETTE[i]|0xff000000);
                if(i==sel) g.stroke(px-4,py-4,34,34,17,2,Ui.TEXT);
                else if(hv>.01f) g.stroke(px-3,py-3,32,32,16,1.5f,Ui.alpha(0xffffff,.5f*hv));
                final int choice=i;
                ui.hit(px-3,py-3,32,32,act(()->UnsClient.STATS.setOption(key,choice)));
            }
        });
    }
    private Row noteRow(String title,String detail,String extra) {
        return new Row(88,title+" "+detail+" "+extra,(x,y,w,h)->{
            chrome(idPrefix+title,x,y,w,h,false);
            ui.iconTile(x+18,y+(h-36)/2,36,"info",Ui.ACCENT2,true);
            ui.clipped(title,x+68,y+14,w-90,15,Ui.TEXT,true);
            ui.clipped(detail,x+68,y+38,w-90,12.5f,Ui.MUTED,false);
            ui.clipped(extra,x+68,y+58,w-90,12,Ui.DIM,false);
        });
    }
    private Row infoRow(String title,String detail) {
        return new Row(64,title+" "+detail,(x,y,w,h)->{
            chrome(idPrefix+title,x,y,w,h,false);
            ui.icon("check",x+22,y+(h-18)/2,18,Ui.OK);
            ui.clipped(title,x+54,y+12,w-76,15,Ui.TEXT,true);
            ui.clipped(detail,x+54,y+36,w-76,12.5f,Ui.MUTED,false);
        });
    }
    private Row keyRow(String label,String detail,String keyLabel,boolean listening,Runnable begin,Runnable clear) {
        return new Row(64,label+" "+detail+" key bind",(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,false);
            float kw=176,kx=x+w-18-kw,ky=y+(h-34)/2;
            float used=kw+16+(clear!=null?76:0);
            ui.clipped(label,x+18,y+12,w-36-used,15,Ui.TEXT,true);
            ui.clipped(detail,x+18,y+36,w-36-used,12.5f,bindNotice.isEmpty()||!listening?Ui.MUTED:Ui.WARN,false);
            ui.button(id+"k",kx,ky,kw,34,keyLabel,Ui.Kind.SECONDARY,listening,begin);
            if(clear!=null) ui.button(id+"c",kx-8-68,ky,68,34,"Clear",Ui.Kind.GHOST,false,clear);
        });
    }
    private Row sliderRow(String label,String detail,String valueText,float value,java.util.function.Consumer<Float> set) {
        return new Row(80,label+" "+detail,(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,false);
            ui.clipped(label,x+18,y+12,w-36-110,15,Ui.TEXT,true);
            ui.clipped(detail,x+18,y+35,w-36-110,12.5f,Ui.MUTED,false);
            float vw=ui.width(valueText,13,true)+22;
            g.round(x+w-18-vw,y+10,vw,26,13,Ui.mix(Ui.FIELD,Ui.ACCENT,.12f));
            g.stroke(x+w-18-vw,y+10,vw,26,13,1,Ui.alpha(Ui.ACCENT,.3f));
            ui.center(valueText,x+w-18-vw/2,y+10+(26-13*Ui.LH)/2,13,Ui.ACCENT,true);
            ui.slider(id,x+18,y+h-28,w-36,value,set);
        });
    }
    private Row stepperRow(String label,String detail,String valueText,Runnable prev,Runnable next,Runnable preview) {
        return new Row(64,label+" "+detail,(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,false);
            float total=34+4+112+4+34+(preview!=null?10+90:0);
            float cx=x+w-18-total,cy=y+(h-34)/2;
            ui.clipped(label,x+18,y+12,w-36-total-14,15,Ui.TEXT,true);
            ui.clipped(detail,x+18,y+36,w-36-total-14,12.5f,Ui.MUTED,false);
            ui.button(id+"<",cx,cy,34,34,"<",Ui.Kind.SECONDARY,false,act(prev));
            g.round(cx+38,cy,112,34,9,Ui.FIELD);
            g.stroke(cx+38,cy,112,34,9,1,Ui.BORDER);
            ui.clipped(valueText,cx+38+(112-Math.min(100,ui.width(valueText,14,true)))/2,cy+(34-14*Ui.LH)/2,100,14,Ui.TEXT,true);
            ui.button(id+">",cx+154,cy,34,34,">",Ui.Kind.SECONDARY,false,act(next));
            if(preview!=null) ui.button(id+"p",cx+198,cy,90,34,"Preview",Ui.Kind.SECONDARY,false,preview);
        });
    }
    private Row actionRow(String label,String detail,String button,boolean primary,Runnable action) {
        return new Row(64,label+" "+detail+" "+button,(x,y,w,h)->{
            String id=idPrefix+label;
            chrome(id,x,y,w,h,false);
            float bw=Math.max(104,ui.width(button,14,true)+34);
            ui.clipped(label,x+18,y+12,w-36-bw-14,15,Ui.TEXT,true);
            ui.clipped(detail,x+18,y+36,w-36-bw-14,12.5f,Ui.MUTED,false);
            ui.button(id+"b",x+w-18-bw,y+(h-34)/2,bw,34,button,primary?Ui.Kind.PRIMARY:Ui.Kind.SECONDARY,false,act(action));
        });
    }
    private Row glowRow() {
        return new Row(64,"entity names glow outline",(x,y,w,h)->{
            String id=idPrefix+"glow";
            chrome(id,x,y,w,h,false);
            ui.text("Entity names",x+18,y+12,15,Ui.TEXT,true);
            ui.clipped(glowEditing?"Edit names, then apply.":"Comma-separated names.",x+18,y+36,170,12.5f,Ui.MUTED,false);
            float fx=x+200,by=y+(h-34)/2;
            if(glowEditing) {
                float bw=84,fw=w-200-18-(bw*2+8)-10,ty=by+(34-13.5f*Ui.LH)/2;
                g.round(fx,by,fw,34,10,Ui.FIELD);
                g.stroke(fx,by,fw,34,10,1.6f,Ui.ACCENT);
                glowInner=fw-24;
                int start=glowVisibleStart();
                String shown=glowDraft.substring(start);
                while(!shown.isEmpty() && ui.width(shown,13.5f,false)>glowInner) shown=shown.substring(0,shown.length()-1);
                if(glowSelectAll && !shown.isEmpty()) g.round(fx+10,by+6,ui.width(shown,13.5f,false)+4,22,5,Ui.alpha(Ui.ACCENT,.3f));
                if(shown.isEmpty()) ui.text("Enter names...",fx+12,ty,13.5f,Ui.DIM,false);
                else ui.text(shown,fx+12,ty,13.5f,Ui.TEXT,false);
                if(((System.nanoTime()/530_000_000L)&1)==0) {
                    float caret=fx+12+ui.width(glowDraft.substring(start,Math.min(glowCursor,glowDraft.length())),13.5f,false);
                    g.fill(caret,by+8,1.4f,18,Ui.ACCENT);
                }
                final float abs=fx+12+ui.offX;final int from=start;
                ui.hit(fx,by,fw,34,()->{
                    int pos=from;
                    while(pos<glowDraft.length()) {
                        int next=glowDraft.offsetByCodePoints(pos,1);
                        if(abs+ui.width(glowDraft.substring(from,next),13.5f,false)>mx) break;
                        pos=next;
                    }
                    glowCursor=pos;glowSelectAll=false;
                });
                ui.button(id+"a",x+w-18-bw*2-8,by,bw,34,"Apply",Ui.Kind.PRIMARY,false,act(this::applyGlowNames));
                ui.button(id+"c",x+w-18-bw,by,bw,34,"Cancel",Ui.Kind.SECONDARY,false,act(this::endGlowEdit));
            } else {
                String names=UnsClient.STATS.textOption("glowNames",EntityGlow.DEFAULT_NAMES);
                float bw=112;
                ui.clipped(names.isBlank()?"No names":names,fx,by+(34-13*Ui.LH)/2,w-200-18-bw-12,13,Ui.MUTED,false);
                ui.button(id+"e",x+w-18-bw,by,bw,34,"Edit names",Ui.Kind.SECONDARY,false,()->{
                    glowDraft=UnsClient.STATS.textOption("glowNames",EntityGlow.DEFAULT_NAMES);
                    glowEditing=true;glowSelectAll=false;glowCursor=glowDraft.length();
                    minecraft.onTextInputFocusChange(this,true);revision++;
                });
            }
        });
    }
    private float glowInner=300;

    // =====================================================================================
    // Module configuration dialog
    // =====================================================================================
    private void openDialog(int index) {
        dialog=index;dScroll=dTarget=0;slayerConfigPage=0;focusSearch(false);binding=false;
        ui.put("dialog",0);revision++;animationUntil=System.nanoTime()+300_000_000L;
    }
    private void closeDialog() {
        endGlowEdit();autoBinding=false;freelookBinding=false;dialog=-1;revision++;
        animationUntil=System.nanoTime()+120_000_000L;
    }
    private int groupOf(int index) {
        for(int i=0;i<MODULE_GROUPS.length;i++) for(int m:MODULE_GROUPS[i]) if(m==index) return i;
        return 0;
    }
    private void drawDialog() {
        ui.hits.clear();ui.blocked=false;
        idPrefix="d:";boxed=true;
        float e=ui.anim("dialog",1,14);
        g.overlay(((int)(0xc0*e)<<24)|0x04060e);
        List<Row> rows=dialogRows(dialog);
        float dw=Math.min(780,W-60),pad=24,gap=8,head=90,foot=72;
        float tabs=dialog==20?54:0;
        float contentH=0;
        for(Row r:rows) contentH+=r.h+gap;
        contentH=Math.max(0,contentH-gap);
        float dh=Math.min(H-40,head+tabs+contentH+26+foot);
        float dx=(W-dw)/2,dy=(H-dh)/2+(1-e)*16;
        ui.rawHit(0,0,W,H,this::closeDialog);
        ui.rawHit(dx,dy,dw,dh,()->{});
        g.shadow(dx,dy,dw,dh,18,18,34);
        g.round(dx,dy,dw,dh,18,Ui.PANEL);
        g.stroke(dx,dy,dw,dh,18,1,Ui.BORDER_HI);
        int tint=GROUP_TINT[groupOf(dialog)];
        ui.iconTile(dx+pad,dy+22,46,MODULE_ICONS[dialog],tint,true);
        float closeX=dx+dw-pad-34;
        float switchX=closeX-18-40;
        boolean on=moduleEnabled(dialog);
        String state=on?"Enabled":"Disabled";
        float stateW=ui.width(state,13,true);
        float titleMax=switchX-10-stateW-(dx+pad+62)-14;
        ui.clipped(MODULE_NAMES[dialog],dx+pad+62,dy+22,Math.max(80,titleMax),21,Ui.TEXT,true);
        ui.clipped(MODULE_DESCRIPTIONS[dialog],dx+pad+62,dy+52,Math.max(80,titleMax),13,Ui.MUTED,false);
        ui.right(state,switchX-10,dy+33+(22-13*Ui.LH)/2,13,on?Ui.mix(Ui.MUTED,Ui.OK,.5f):Ui.DIM,true);
        ui.switchVisual("dlgEnable",switchX,dy+33,on);
        ui.hit(switchX-stateW-14,dy+26,stateW+14+40+6,36,()->toggleModule(dialog));
        float chv=ui.hover("dlgClose",closeX,dy+27,34,34);
        g.round(closeX,dy+27,34,34,10,Ui.mix(Ui.CARD,Ui.CARD_HI,chv));
        g.stroke(closeX,dy+27,34,34,10,1,Ui.mix(Ui.BORDER,Ui.BORDER_HI,chv));
        ui.icon("close",closeX+9,dy+36,16,Ui.mix(Ui.MUTED,Ui.TEXT,chv));
        ui.hit(closeX,dy+27,34,34,this::closeDialog);
        g.fill(dx+1,dy+head-1,dw-2,1,Ui.BORDER);
        if(tabs>0) {
            String[] names={"Tracking","Indicators","Timers & chat","Audio & rewards","Extras","Color"};
            ui.segmented("slayerTabs",dx+pad,dy+head+10,34,names,slayerConfigPage,60,i->{
                slayerConfigPage=i;dScroll=dTarget=0;revision++;
            });
        }
        float ly=dy+head+tabs,lh=dh-head-tabs-foot;
        dMax=Math.max(0,contentH+26-lh);
        dTarget=Math.min(dTarget,dMax);dScroll=Math.min(dScroll,dMax);
        ui.viewport(dx+1,ly,dw-2,lh);
        float ox=dx+pad,oy=ly+10-dScroll;
        ui.origin(ox,oy);
        float ry=0;
        for(Row r:rows) {r.draw.draw(0,ry,dw-pad*2,r.h);ry+=r.h+gap;}
        ui.endOrigin(ox,oy);
        ui.endViewport();
        ui.scrollbar(dx+dw-9,ly+6,lh-12,dScroll,dMax);
        float fy=dy+dh-foot;
        g.fill(dx+1,fy,dw-2,1,Ui.BORDER);
        ui.icon("check",dx+pad,fy+(foot-16)/2,16,Ui.OK);
        ui.text("Changes are saved automatically",dx+pad+24,fy+(foot-13*Ui.LH)/2,13,Ui.DIM,false);
        float bx=dx+dw-pad-120;
        ui.button("dlgDone",bx,fy+(foot-40)/2,120,40,"Done",Ui.Kind.PRIMARY,false,this::closeDialog);
        if(dialog!=8) {
            final int index=dialog;
            ui.button("dlgReset",bx-10-160,fy+(foot-40)/2,160,40,"Reset to defaults",Ui.Kind.SECONDARY,false,
                act(()->resetConfig(index)));
        }
    }

    private static final String[][][] SLAYER_PAGES={
        {{"hud","Slayer HUD","Show the active quest."},{"bossBar","Boss bar","Show the tracked boss's health."},
         {"bossGlow","Boss glow","Outline the tracked boss."},{"miniGlow","Miniboss glow","Outline nearby Slayer minibosses."},
         {"bossAlert","Boss alert","Show a title when the boss spawns."},{"miniAlert","Miniboss alert","Show a title for nearby minibosses."}},
        {{"attunement","Blaze attunement","Color the Demonlord by its attunement."},{"holyIce","Holy Ice indicator","Show the Twinclaws warning."},
         {"stake","Stake indicator","Show the Vampire vulnerability indicator."},{"mania","Mania indicator","Show the Vampire Mania warning."},
         {"miniName","Miniboss names","Include the miniboss name in alerts."},{"firePillar","Fire pillar alert","Show nearby Demonlord pillar countdowns."}},
        {{"timer","Slayer timer","Report kill times and save personal bests."},{"callFail","Maddox on failure","Offer a clickable call after failure or cancellation."},
         {"callKill","Maddox on kill","Offer a clickable call after a kill."},{"hideMiniChat","Hide miniboss chat","Suppress miniboss spawn messages."},
         {"hideShieldChat","Hide shield chat","Suppress Hellion Shield messages."},{"beacons","Beacon markers","Mark nearby Voidgloom beacons."}},
        {{"laser","Laser timer","Show the Voidgloom riding phase timer."},{"rewards","Reward highlights","Highlight unclaimed Slayer rewards."},
         {"muteSpider","Mute spider sounds","Mute selected Spider Slayer area sounds."},{"muteWolf","Mute wolf sounds","Mute wolf sounds in the Park and Hub."},
         {"muteBlaze","Mute blaze sounds","Mute selected Crimson Isle sounds."},{"muteEnderman","Mute Enderman sounds","Mute Enderman sounds in the End."}},
        {{"effigies","Effigy waypoints","Mark unbroken effigies in Stillgore Ch\u00e2teau."},{"heal","Healing indicator","Warn when health is below the threshold."},
         {"yang","Yang Glyph alert","Warn when the Voidgloom holds a beacon."},{"nukekubi","Nukekubi highlights","Outline nearby Nukekubi heads."}}
    };
    private static final Set<String> SLAYER_OFF_BY_DEFAULT=Set.of("miniName","callKill","hideMiniChat","hideShieldChat",
        "muteSpider","muteWolf","muteBlaze","muteEnderman");
    private Row slayerToggle(String key,String label,String detail) {
        boolean value=UnsClient.STATS.flag("slayer."+key,!SLAYER_OFF_BY_DEFAULT.contains(key));
        return toggleRow(label,detail,value,()->UnsClient.STATS.setFlag("slayer."+key,!value));
    }
    private List<Row> dialogRows(int index) {
        List<Row> rows=new ArrayList<>();
        switch(index) {
            case 3 -> {
                rows.add(choicesRow("Visibility","When to show markers",new String[]{"Always","After completion"},
                    UnsClient.STATS.emissariesOnlyDone()?1:0,i->UnsClient.STATS.setEmissariesOnlyDone(i==1)));
                boolean closest=UnsClient.STATS.flag("emissaryClosest",false);
                rows.add(toggleRow("Closest only","Show the nearest emissary to your position.",closest,
                    ()->UnsClient.STATS.setFlag("emissaryClosest",!closest)));
            }
            case 8 -> {
                rows.add(noteRow("Waypoint sharing","Sharing stays enabled while the minimap is active.",
                    "Lobby IDs and discovered coordinates are shared with hysky.de."));
                rows.add(noteRow("Connection","Status: "+CrystalSharing.status(),
                    "Authentication uses your profile ID, public key and signed verification data."));
            }
            case 9 -> {
                String key=autoBinding?"Press a key or mouse button":
                    UnsClient.autoClickKey.isUnbound()?"Not bound":UnsClient.autoClickKey.getTranslatedKeyMessage().getString();
                rows.add(keyRow("Hold key","Hold to repeat left click.",key,autoBinding,()->autoBinding=true,
                    ()->setAutoKey(InputConstants.UNKNOWN)));
                int cps=UnsClient.STATS.clickRate();
                rows.add(sliderRow("Click rate","Clicks per second while the key is held.",cps+" CPS",(cps-1)/9f,
                    t->UnsClient.STATS.setClickRate(1+Math.round(9*t))));
                rows.add(infoRow("Timing","Timing variation remains fixed at \u00b110%."));
            }
            case 10 -> {
                boolean block=UnsClient.STATS.flag("blockWrong",true);
                rows.add(toggleRow("Block incorrect clicks","Prevent clicks on incorrect experiment tiles.",block,
                    ()->UnsClient.STATS.setFlag("blockWrong",!block)));
            }
            case 12 -> {
                rows.add(colorRow("Glow color","ghostColor",0));
                rows.add(noteRow("Rendering","Uses Minecraft's native glowing outline.","The selected color applies to ghosts in the Dwarven Mines."));
            }
            case 13 -> {
                rows.add(colorRow("Health color","healthColor",2));
                rows.add(colorRow("Mana color","manaColor",4));
                rows.add(actionRow("Position and size","Move and resize each bar in the HUD editor.","Open HUD editor",false,this::openHudEditor));
            }
            case 15 -> {
                boolean item=UnsClient.STATS.flag("thirdPersonItem",false);
                rows.add(toggleRow("Render held items","Keep the held item visible while your body is hidden.",item,
                    ()->UnsClient.STATS.setFlag("thirdPersonItem",!item)));
            }
            case 16 -> {
                rows.add(colorRow("Title color","abilityColor",1));
                rows.add(choicesRow("Duration","Time the title stays on screen",new String[]{"2 sec","3 sec","5 sec"},
                    UnsClient.STATS.option("abilityDuration",1,3),i->UnsClient.STATS.setOption("abilityDuration",i)));
                rows.add(choicesRow("Title size","Screen width limits the maximum size",
                    new String[]{"75%","100%","125%","150%","200%","225%","250%"},
                    UnsClient.STATS.option("abilitySize",1,7),i->UnsClient.STATS.setOption("abilitySize",i)));
                int sound=UnsClient.STATS.option("abilitySound",2,AbilityReady.SOUNDS.length);
                rows.add(stepperRow("Sound","Choose and preview a notification",AbilityReady.SOUNDS[sound],
                    ()->changeAbilitySound(sound-1),()->changeAbilitySound(sound+1),()->AbilityReady.playSound(sound)));
                rows.add(stepperRow("Sound volume","Adjust in 25% steps, up to 300%.",AbilityReady.volumePercent()+"%",
                    ()->changeAbilityVolume(-1),()->changeAbilityVolume(1),()->AbilityReady.playSound(sound)));
                boolean chat=UnsClient.STATS.flag("abilityChat",true);
                rows.add(toggleRow("Chat message","Show the local Uns message when an ability is ready.",chat,
                    ()->UnsClient.STATS.setFlag("abilityChat",!chat)));
            }
            case 17 -> {
                rows.add(glowRow());
                boolean exact=UnsClient.STATS.flag("glowExact",false);
                rows.add(toggleRow("Exact name match","Match the whole name instead of any part.",exact,
                    ()->UnsClient.STATS.setFlag("glowExact",!exact)));
                rows.add(colorRow("Outline color","entityColor",0));
            }
            case 18 -> {
                rows.add(choicesRow("Camera distance","Scroll to adjust while freelook is active.",
                    new String[]{"2","4","6","8","12","16","20"},
                    UnsClient.STATS.option("freelookDistance",1,7),i->UnsClient.STATS.setOption("freelookDistance",i)));
                String key=freelookBinding?"Press a key":UnsClient.freelookKey.isUnbound()?"Not bound":
                    UnsClient.freelookKey.getTranslatedKeyMessage().getString();
                rows.add(keyRow("Toggle key","Optional key to turn freelook on or off.",key,freelookBinding,
                    ()->freelookBinding=true,()->setFreelookKey(InputConstants.UNKNOWN)));
                rows.add(noteRow("Camera controls","Move your mouse to look around while freelook is active.",
                    "Toggle again to restore your previous camera view."));
            }
            case 20 -> {
                if(slayerConfigPage<5) {
                    for(String[] t:SLAYER_PAGES[slayerConfigPage]) rows.add(slayerToggle(t[0],t[1],t[2]));
                    if(slayerConfigPage==4) rows.add(choicesRow("Healing threshold","Health in hearts.",
                        new String[]{"1","2","3","4","5","6","7","8","9","10"},
                        UnsClient.STATS.option("slayerHealThreshold",3,10),i->UnsClient.STATS.setOption("slayerHealThreshold",i)));
                } else rows.add(colorRow("Slayer highlight color","slayerColor",1));
            }
            case 21 -> {
                rows.add(choicesRow("Display time","Seconds per notification.",new String[]{"1 sec","2 sec","3 sec","4 sec"},
                    UnsClient.STATS.option("dropDuration",1,4),i->UnsClient.STATS.setOption("dropDuration",i)));
                rows.add(choicesRow("Text size","Maximum size before fitting the screen.",new String[]{"100%","150%","200%","250%"},
                    UnsClient.STATS.option("dropSize",0,4),i->UnsClient.STATS.setOption("dropSize",i)));
                boolean sound=UnsClient.STATS.flag("dropSound",true);
                rows.add(toggleRow("Notification sound","Play a chime for each drop.",sound,()->UnsClient.STATS.setFlag("dropSound",!sound)));
                rows.add(actionRow("Preview","Turns alerts on and shows a sample drop.","Show preview",true,()->{
                    UnsClient.STATS.setFlag("dropAlerts",true);DropAlerts.preview();closeDialog();
                }));
            }
            default -> rows.add(infoRow("Module settings","This module has no extra options."));
        }
        return rows;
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
                UnsClient.STATS.setOption("abilityColor",1);UnsClient.STATS.setOption("abilityDuration",1);
                UnsClient.STATS.setOption("abilitySize",1);UnsClient.STATS.setOption("abilitySound",2);
                UnsClient.STATS.setOption("abilityVolume",2);UnsClient.STATS.setFlag("abilityChat",true);
            }
            case 17 -> {
                endGlowEdit();UnsClient.STATS.setTextOption("glowNames",EntityGlow.DEFAULT_NAMES);
                UnsClient.STATS.setFlag("glowExact",false);UnsClient.STATS.setOption("entityColor",0);
            }
            case 18 -> UnsClient.STATS.setOption("freelookDistance",1);
            case 20 -> {
                for(String[][] page:SLAYER_PAGES) for(String[] t:page)
                    UnsClient.STATS.setFlag("slayer."+t[0],!SLAYER_OFF_BY_DEFAULT.contains(t[0]));
                UnsClient.STATS.setOption("slayerHealThreshold",3);UnsClient.STATS.setOption("slayerColor",1);
            }
            case 21 -> {
                UnsClient.STATS.setOption("dropDuration",1);UnsClient.STATS.setOption("dropSize",0);
                UnsClient.STATS.setFlag("dropSound",true);
            }
        }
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
    private void setFreelookKey(InputConstants.Key key) {
        UnsClient.freelookKey.setKey(key);KeyMapping.resetMapping();minecraft.options.save();freelookBinding=false;revision++;
    }
    private void setAutoKey(InputConstants.Key key) {
        UnsClient.autoClickKey.setKey(key);KeyMapping.resetMapping();minecraft.options.save();autoBinding=false;revision++;
    }
    private void endGlowEdit() {
        if(glowEditing) minecraft.onTextInputFocusChange(this,false);
        glowEditing=false;glowSelectAll=false;
    }
    private int glowVisibleStart() {
        int start=Math.min(glowCursor,glowDraft.length());
        while(start>0) {
            int prev=glowDraft.offsetByCodePoints(start,-1);
            if(ui.width(glowDraft.substring(prev,Math.min(glowCursor,glowDraft.length())),13.5f,false)>glowInner-6) break;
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

    // =====================================================================================
    // Input
    // =====================================================================================
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(freelookBinding) {setFreelookKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;}
        if(autoBinding) {setAutoKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;}
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event,doubleClick);
        mx=(event.x()-panelX)/scale;my=(event.y()-panelY)/scale;ui.mx=mx;ui.my=my;
        for(int i=ui.hits.size()-1;i>=0;i--) {
            Ui.Hit hit=ui.hits.get(i);
            if(hit.contains(mx,my)) {
                searchClicked=false;binding=false;
                hit.action().run();
                if(!searchClicked) focusSearch(false);
                forceRedraw=true;
                return true;
            }
        }
        focusSearch(false);binding=false;
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(ui.drag!=null) {
            mx=(event.x()-panelX)/scale;ui.mx=mx;
            ui.dragTo(mx);forceRedraw=true;
            return true;
        }
        return super.mouseDragged(event,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(ui.drag!=null) {ui.drag=null;ui.dragId="";UnsClient.STATS.save();forceRedraw=true;revision++;return true;}
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(dialog>=0) {dTarget=Math.max(0,Math.min(dMax,dTarget-(float)vertical*56));return true;}
        double lx=(x-panelX)/scale,ly=(y-panelY)/scale;
        if(page==Page.PROFILE && placeRect[2]>0 && lx>=placeRect[0] && lx<placeRect[0]+placeRect[2]
            && ly>=placeRect[1] && ly<placeRect[1]+placeRect[3]) {
            int max=Math.max(0,UnsClient.STATS.locations().size()-6);
            if(vertical!=0 && max>0) {placeScroll=Math.max(0,Math.min(max,placeScroll+(vertical>0?-1:1)));return true;}
        }
        targetScroll=Math.max(0,Math.min(maxScroll,targetScroll-(float)vertical*64));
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
            revision++;return true;
        }
        if(glowEditing) {
            revision++;
            if(event.key()==InputConstants.KEY_ESCAPE) {endGlowEdit();return true;}
            if(event.key()==InputConstants.KEY_RETURN) {applyGlowNames();UnsClient.STATS.save();return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_A) {glowSelectAll=true;return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_C) {
                if(glowSelectAll) minecraft.keyboardHandler.setClipboard(glowDraft);return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_V) {
                insertGlow(minecraft.keyboardHandler.getClipboard().replaceAll("[\\p{Cntrl}]",""));return true;
            }
            int key=event.key();
            if(key==InputConstants.KEY_LEFT || key==InputConstants.KEY_RIGHT || key==InputConstants.KEY_HOME || key==InputConstants.KEY_END) {
                if(key==InputConstants.KEY_HOME) glowCursor=0;
                else if(key==InputConstants.KEY_END) glowCursor=glowDraft.length();
                else if(key==InputConstants.KEY_LEFT) glowCursor=glowSelectAll?0:glowCursor>0?glowDraft.offsetByCodePoints(glowCursor,-1):0;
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
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setAutoKey(key);
            }
            revision++;return true;
        }
        if(dialog>=0) {
            if(event.key()==InputConstants.KEY_ESCAPE) closeDialog();
            return true;
        }
        if(binding) {
            binding=false;revision++;
            if(event.key()!=InputConstants.KEY_ESCAPE) {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key!=InputConstants.UNKNOWN && minecraft.options.keyFullscreen.matches(key)) {
                    bindNotice="That key controls fullscreen. Choose another key.";
                    return true;
                }
                bindNotice="";
                UnsClient.openKey.setKey(key);
                KeyMapping.resetMapping();minecraft.options.save();
            }
            return true;
        }
        if(searchFocus) {
            revision++;
            if(event.key()==InputConstants.KEY_ESCAPE || event.key()==InputConstants.KEY_RETURN) {focusSearch(false);return true;}
            if(event.key()==InputConstants.KEY_BACKSPACE && !query.isEmpty()) {
                query=selectAll?"":query.substring(0,query.offsetByCodePoints(query.length(),-1));
                selectAll=false;scroll=0;targetScroll=0;return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_A) {selectAll=true;return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_V) {
                String paste=minecraft.keyboardHandler.getClipboard().replaceAll("[\\p{Cntrl}]","");
                query=(selectAll?"":query)+paste;
                if(query.length()>80) query=query.substring(0,80);
                selectAll=false;scroll=0;targetScroll=0;return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_C) {minecraft.keyboardHandler.setClipboard(query);return true;}
            return true;
        }
        return super.keyPressed(event);
    }
    @Override public boolean charTyped(CharacterEvent event) {
        if(glowEditing && !Character.isISOControl(event.codepoint())) {
            insertGlow(event.codepointAsString());revision++;return true;
        }
        if(searchFocus && query.length()<80 && !Character.isISOControl(event.codepoint())) {
            if(selectAll) query="";
            selectAll=false;query+=event.codepointAsString();scroll=0;targetScroll=0;revision++;return true;
        }
        return super.charTyped(event);
    }
    @Override public void removed() {
        endGlowEdit();focusSearch(false);surface.close();lastSignature="";lastDraw=0;super.removed();
    }
}
