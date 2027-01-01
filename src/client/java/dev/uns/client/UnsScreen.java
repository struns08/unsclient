package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.dungeon.DungeonCatalog;
import dev.uns.client.dungeon.DungeonHistory;
import dev.uns.client.dungeon.RoomCommands;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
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
    private enum Page { PROFILE, MODULES, WEBHOOKS, SETTINGS, SKILL_XP, FORGE_APP }
    private static final String[] PAGE_TITLES={"Profile","Modules","Webhooks","Settings","Skill XP","Forge App"};
    private static final String[] PAGE_SUBTITLES={"Your overview and activity","Manage modules","Discord and integrations","Client settings","Your tracked skill gains","Phone pairing and Forge synchronization"};
    private static final String[] PAGE_ICONS={"user","grid","globe","gear","up","anvil"};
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
    private int selectedModuleGroup, skillPeriod;
    private boolean forceRedraw;

    // Input state.
    private KeyMapping moduleBinding;
    private boolean searchFocus,selectAll,binding,autoBinding,freelookBinding,itemSearchBinding,zoomBinding,textEditing,textSelectAll,slayerLocationsExpanded,routeExpanded;
    private String query="",bindNotice="",textDraft="",textEditingKey="";
    private int textCursor,placeScroll,dialogPage,dialog=-1;
    private int partyEditor=-1;
    private static final int LOCATION_PAGE=6;
    private List<SlayerLocations.Place> places=List.of();
    private int locationOffset,locationMax;
    private String locationQuery="";
    private String profitItemQuery="";
    private String eventQuery="";
    private int eventOffset;
    private boolean playerGlowExpanded;
    private int playerGlowOffset;
    private String playerGlowDraft="";
    private int profitItemOffset;
    private List<ProfitItemChoice> cachedProfitItemChoices=List.of();
    private float textInner=300;
    private long hudResetArmedUntil;
    private boolean searchClicked,boxed;

    // Geometry recorded while drawing, used by later input handling.
    private float[] placeRect=new float[4],chartRect=new float[4];
    private final List<Face> faces=new ArrayList<>();
    private Face profileFace;
    private record Face(float x,float y,float size,float top,float bottom) {}
    private record Row(float h,String keys,RowDraw draw) {}
    private interface RowDraw { void draw(float x,float y,float w,float h); }

    private boolean moduleEnabled(int i) {
        if(i==VanquisherTracker.MODULE) return VanquisherTracker.enabled();
        if(i==105) return AutoJoinSkyblock.enabled();
        if(i==106) return ItemCollectionLog.enabled();
        if(i==Navigation.MODULE) return Navigation.enabled();
        if(i==87) return EtherwarpOverlay.enabled();
        if(i==88) return UnsClient.STATS.flag("confirmDisconnect",false);
        if(i==89) return CommandKeybinds.enabled();
        if(i==90) return MouseLock.enabled();
        if(i==SweepOverlay.MODULE) return SweepOverlay.enabled();
        if(i==TreeRegrowth.MODULE) return TreeRegrowth.enabled();
        if(i==EquipmentReminders.MODULE) return EquipmentReminders.enabled();
        if(i==ForagingTracker.MODULE) return ForagingTracker.enabled();
        if(i==ChatWaypoints.MODULE) return ChatWaypoints.enabled();
        if(i==RareDropLog.MODULE) return RareDropLog.enabled();
        if(i==SlayerSessionSummary.MODULE) return SlayerSessionSummary.enabled();
        if(i==FishingHotspots.MODULE) return FishingHotspots.enabled();
        if(i==TooltipScroll.MODULE) return TooltipScroll.enabled();
        if(i==RescueSolver.MODULE) return RescueSolver.enabled();
        if(i==PlayerProfileViewer.MODULE) return PlayerProfileViewer.enabled();
        if(i==GlowingEnchants.MODULE) return GlowingEnchants.enabled();
        if(i==MiningAreaOverlays.SPREAD_MODULE) return MiningAreaOverlays.spreadEnabled();
        if(i==MiningAreaOverlays.PICKOBULUS_MODULE) return MiningAreaOverlays.pickobulusEnabled();
        if(i==ItemInfoTooltips.MODULE) return ItemInfoTooltips.enabled();
        if(i==KuudraTools.MODULE) return KuudraTools.enabled();
        if(DungeonTools.isModule(i)) return DungeonTools.group(i);
        return switch(i) {
            case 0 -> false;
            case 1 -> UnsClient.STATS.trackLocations;
            case 2 -> UnsClient.STATS.commissionMarkers;
            case 9 -> UnsClient.STATS.autoClickEnabled();
            case 10 -> UnsClient.STATS.flag("experiments",false);
            case 11 -> UnsClient.STATS.flag("particles",false);
            case 12,17,28,60 -> EntityGlow.module(i).enabled();
            case 13 -> UnsClient.STATS.flag("bars",false);
            case 14 -> UnsClient.STATS.flag("rarity",false);
            case 15 -> UnsClient.STATS.flag("hideThirdPerson",false);
            case 16 -> UnsClient.STATS.flag("abilityReady",false);
            case 18 -> Freelook.active();
            case 19 -> UnsClient.STATS.flag("hidePlayerFire",false);
            case 20 -> UnsClient.STATS.flag("slayer",false);
            case 21 -> UnsClient.STATS.flag("dropAlerts",false);
            case 22 -> UnsClient.STATS.flag("abilityCooldownHud",false);
            case 23 -> UnsClient.STATS.flag("eventAlerts",false);
            case 24 -> UnsClient.STATS.flag("forgeAlerts",false);
            case 25 -> UnsClient.STATS.flag("fireSaleAlerts",false);
            case 26 -> false;
            case 27 -> UnsClient.STATS.flag("fuelNotifications",false);
            case 29 -> UnsClient.STATS.flag("hideXpBalls",false);
            case 30 -> false;
            case 31 -> UnsClient.STATS.flag("sackNotifications",true);
            case 32 -> UnsClient.STATS.flag("completedCommission",false);
            case 33 -> UnsClient.STATS.flag("sackValue",true);
            case 34 -> UnsClient.STATS.flag("partyAssist",false);
            case 35 -> UnsClient.STATS.flag("copyMessage",true);
            case 36 -> UnsClient.STATS.flag("metalDetectorSolver",false);
            case 37 -> UnsClient.STATS.flag("itemSearch",true);
            case 38 -> UnsClient.STATS.flag("commissionHighlight",false);
            case 39 -> UnsClient.STATS.flag("fishingTimer",false);
            case 40 -> UnsClient.STATS.flag("storagePreview",false);
            case 41 -> UnsClient.STATS.flag("treasureChestSolver",false);
            case 42 -> UnsClient.STATS.flag("petDisplay",false);
            case 43 -> UnsClient.STATS.flag("quickFish",false);
            case 44 -> UnsClient.STATS.flag("supercraftSackGrab",false);
            case 45 -> UnsClient.STATS.flag("drillLoreCleanup",false);
            case 46 -> UnsClient.STATS.flag("hotmHelper",false);
            case 47 -> UnsClient.STATS.flag("profitTracker",false);
            case 48 -> CraftHelper.enabled();
            case 49 -> UnsClient.STATS.flag("secretStuff",false);
            case 50 -> UnsClient.STATS.flag("forgeTimerHud",false);
            case 51 -> UnsClient.STATS.flag("hideEnchantDescriptions",false);
            case 52 -> UnsClient.STATS.flag("playerGlow",false);
            case 53 -> UnsClient.STATS.flag("zoom",true);
            case 54 -> UnsClient.STATS.flag("fullbright",false);
            case 55 -> UnsClient.STATS.flag("heldItemVisuals",false);
            case 56 -> CustomHotbar.enabled();
            case 57 -> CustomChat.enabled();
            case 58 -> CustomChat.globalFont();
            case 61 -> ProgrammableFarmer.enabled();
            case 62 -> RedSandFarmer.enabled();
            case 63 -> PictureInPicture.enabled();
            case 64 -> Diana.enabled();
            case 65 -> SlotSwapping.enabled();
            default -> UnsClient.STATS.extra(i-3);
        };
    }

    public UnsScreen() { super(Component.literal("Uns")); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
        // The dashboard supplies its own overlay over the live world.
    }

    // =====================================================================================
    // Frame
    // =====================================================================================
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
        if(width<=0 || height<=0) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        // Pick a virtual window size from the GUI size so text is readable at every GUI scale.
        float mul=switch(UnsClient.STATS.option("uiScale",1,3)) { case 0 -> .86f; case 2 -> 1.2f; default -> 1f; };
        int gs=Math.max(1,minecraft.getWindow().getGuiScale());
        float s=Math.min(Math.max(.68f,1.10f/gs)*mul,Math.min(width*.95f/MIN_W,height*.93f/MIN_H));
        panelWidth=Math.max(1,Math.round(Math.min(MAX_W,width*.95f/s)*s));
        panelHeight=Math.max(1,Math.round(Math.min(MAX_H,height*.93f/s)*s));
        W=panelWidth/s;H=panelHeight/s;scale=s;
        panelX=(width-panelWidth)/2;panelY=(height-panelHeight)/2;
        long now=System.nanoTime();
        boolean motion=UnsClient.STATS.flag("uiAnimations",true);
        float openT=motion?Math.min(1,(now-openedAt)/200_000_000f):1;
        float open=1-(float)Math.pow(1-openT,3);
        panelY+=Math.round((1-open)*10);
        mx=(mouseX-panelX)/scale;my=(mouseY-panelY)/scale;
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
        sig.append(page).append('|').append(query).append('|').append(width).append('x').append(height).append('@').append(gs)
            .append('|').append(Math.round(scroll*4)).append('|').append(Math.round(dScroll*4))
            .append('|').append(ui.topHit()).append('|').append(revision).append('|').append(dialog)
            .append('|').append(binding).append(autoBinding).append(freelookBinding).append(bindNotice)
            .append('|').append(searchFocus).append(selectAll).append(textEditing).append(textSelectAll)
            .append(textEditingKey).append(textDraft).append(textCursor).append('|').append(dialogPage).append('|').append(slayerLocationsExpanded).append('|').append(placeScroll)
            .append('|').append(duration(UnsClient.STATS.daily(LocalDate.now())))
            .append('|').append(page==Page.PROFILE?duration(UnsClient.STATS.seconds):"").append('|').append(ui.drag!=null)
            .append('|').append(page==Page.PROFILE || page==Page.SKILL_XP?SkillTracker.revision:0).append('|').append(skillPeriod)
            .append('|').append(chartIndex()).append('|').append(hudResetArmedUntil>System.nanoTime())
            .append('|').append(UnsClient.STATS.flag("uiAnimations",true));
        if(searchFocus || textEditing) sig.append('|').append((now/530_000_000L)&1);
        long mask=0;
        for(int i=0;i<MODULE_NAMES.length;i++) mask=31*mask+(moduleEnabled(i)?1:0);
        sig.append('|').append(mask);
        if(dialog==8) sig.append(CrystalSharing.status());
        if(dialog==49) sig.append(LtrClient.status()).append(LtrClient.optedIn());
        if(page==Page.FORGE_APP) sig.append(ForgeRelaySync.revision()).append(System.currentTimeMillis()/1000);
        String signature=sig.toString();

        boolean opening=openT<1;
        boolean animating=motion && (now<animationUntil || opening);
        if((!signature.equals(lastSignature) || animating || wasAnimating || forceRedraw) && (lastDraw==0 || now-lastDraw>=16_000_000L)) {
            // One texel per display pixel on every page. Avoid scaling an already
            // antialiased glyph a second time, especially on the Modules page.
            int tw=panelWidth*gs,th=panelHeight*gs;
            if(Math.max(tw,th)>4096) {float k=4096f/Math.max(tw,th);tw=Math.round(tw*k);th=Math.round(th*k);}
            surface.resize(tw,th);
            g.begin(surface.pixels(),surface.width(),surface.height(),tw/W);
            drawDashboard(now);
            g.end();
            surface.upload();
            lastSignature=signature;lastDraw=now;wasAnimating=animating || ui.busy;forceRedraw=false;
            if(ui.busy) animationUntil=Math.max(animationUntil,now+60_000_000L);
        }
        graphics.fill(0,0,width,height,((int)(0x70*open)<<24)|0x070914);
        surface.draw(graphics,panelX,panelY,panelWidth,panelHeight);
        if(!opening && dialog<0 && minecraft.player!=null) {
            for(Face f:faces) {
                if(f.y<f.top || f.y+f.size>f.bottom) continue;
                PlayerFaceExtractor.extractRenderState(graphics,minecraft.player.getSkin(),
                    panelX+Math.round(f.x*scale),panelY+Math.round(f.y*scale),Math.max(1,Math.round(f.size*scale)));
            }
            if(profileFace!=null) {
                Face f=profileFace;
                int left=panelX+Math.round(f.x*scale),top=panelY+Math.round(f.top*scale);
                int bottom=panelY+Math.round(f.bottom*scale);
                if(bottom>top && f.y+f.size>f.top && f.y<f.bottom) {
                    graphics.enableScissor(left,top,left+Math.max(1,Math.round(f.size*scale)),bottom);
                    PlayerFaceExtractor.extractRenderState(graphics,minecraft.player.getSkin(),
                        left,panelY+Math.round(f.y*scale),Math.max(1,Math.round(f.size*scale)));
                    graphics.disableScissor();
                }
            }
            NotificationHud.renderScreenPreview(graphics);
            RareDropTitle.renderScreenPreview(graphics);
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
        faces.clear();profileFace=null;
        g.gradientRound(0,0,W,H,16,Ui.mix(Ui.BG,Ui.PANEL,.32f),Ui.BG);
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
        placeScroll=0;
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
        float hv=ui.hover(id,x,y,w,38),selected=ui.anim("nav:"+id,active?1:0,17);
        if(selected>.005f) {
            g.gradientH(x,y,w,38,11,Ui.alpha(Ui.ACCENT,.21f*selected),Ui.alpha(Ui.ACCENT,.07f*selected));
            g.stroke(x,y,w,38,11,1,Ui.alpha(Ui.ACCENT,.28f*selected));
            g.round(x-8,y+19-9*selected,3,18*selected,1.5f,Ui.alpha(Ui.ACCENT,selected));
        } else if(hv>.01f) g.round(x,y,w,38,11,Ui.alpha(0xffffff,.05f*hv));
        float shift=ui.motion?Math.round(3*hv):0;
        ui.icon(icon,x+13+shift,y+10,18,Ui.mix(Ui.mix(Ui.MUTED,Ui.TEXT,hv),Ui.ACCENT,selected));
        ui.text(label,x+42+shift,y+(38-15*Ui.LH)/2,15,active?Ui.TEXT:Ui.mix(Ui.MUTED,Ui.TEXT,hv),active);
        ui.hit(x,y,w,38,action);
    }
    private void sidebar() {
        float sx=8,sy=8,sw=SIDE_W,sh=H-16;
        ui.card(sx,sy,sw,sh,14,Ui.SIDE,Ui.BORDER);
        ui.icon("peter",24,24,38,Ui.TEXT);
        ui.text("Larp",74,22,24,Ui.TEXT,true);
        ui.caps("Skyblock client",75,50,Ui.DIM);
        float y=84;
        g.fill(24,y-6,sw-32,1,Ui.BORDER);
        boolean compact=H<760;
        float navStep=compact?38:42;
        ui.caps("Main",26,y+4,Ui.DIM);y+=24;
        for(Page p:Page.values()) {
            if(p==Page.SETTINGS || p==Page.SKILL_XP || p==Page.FORGE_APP) continue;
            navItem(y,"nav"+p,PAGE_ICONS[p.ordinal()],PAGE_TITLES[p.ordinal()],page==p,()->go(p));
            y+=navStep;
            if(p==Page.PROFILE) {
                navItem(y,"navXp","up","Skill XP",page==Page.SKILL_XP,()->go(Page.SKILL_XP));y+=navStep;
            }
            if(p==Page.MODULES && page==Page.MODULES) y=modulesSubnav(y,compact);
        }
        y+=6;
        ui.caps("Configuration",26,y+2,Ui.DIM);y+=22;
        navItem(y,"navSettings","gear","Settings",page==Page.SETTINGS,()->go(Page.SETTINGS));y+=navStep;
        navItem(y,"navForgeApp","anvil","Forge App",page==Page.FORGE_APP,()->go(Page.FORGE_APP));y+=navStep;
        y+=6;
        ui.caps("Options",26,y+2,Ui.DIM);y+=22;
        navItem(y,"navHud","hud","HUD editor",false,this::openHudEditor);
        // Player chip.
        float cy=sy+sh-62;
        if(y+44>cy) return;
        ui.card(16,cy,sw-16,54,12,Ui.CARD,Ui.BORDER);
        if(minecraft.player==null) ui.icon("user",33,cy+17,20,Ui.TEXT);
        else faces.add(new Face(26,cy+10,34,ui.viewTop(),1e9f));
        ui.clipped(playerName(),72,cy+9,sw-84,14,Ui.TEXT,true);
        ui.clipped("Today "+duration(UnsClient.STATS.daily(LocalDate.now())),72,cy+29,sw-84,12,Ui.DIM,false);
    }
    private float modulesSubnav(float y,boolean compact) {
        float rowH=compact?23:27;
        for(int i=0;i<MODULE_GROUPS.length;i++) {
            float hv=ui.hover("sub"+i,16,y,SIDE_W-24,rowH);
            boolean on=i==selectedModuleGroup;
            if(on) g.round(36,y+2,SIDE_W-38,rowH-4,8,Ui.alpha(GROUP_TINT[i],.10f));
            ui.dot(48,y+rowH/2,on?3.4f:2.6f,on?GROUP_TINT[i]:Ui.alpha(GROUP_TINT[i],.45f));
            ui.text(GROUP_NAMES[i],62,y+(rowH-13*Ui.LH)/2,13,on?Ui.TEXT:Ui.mix(Ui.MUTED,Ui.TEXT,hv),on);
            final int group=i;
            ui.hit(16,y,SIDE_W-24,rowH,()->{
                selectedModuleGroup=group;scroll=targetScroll=0;revision++;forceRedraw=true;
                pageStarted=System.nanoTime();animationUntil=pageStarted+320_000_000L;
            });
            y+=rowH;
        }
        return y+2;
    }

    private void header() {
        float hx=SIDE_W+16,hy=8,hw=W-hx-8,hh=56;
        ui.card(hx,hy,hw,hh,14,Ui.PANEL,Ui.BORDER);
        int p=page.ordinal();
        boolean searchable=page==Page.MODULES || page==Page.SETTINGS;
        String title=page==Page.MODULES?GROUP_NAMES[selectedModuleGroup]:PAGE_TITLES[p];
        String subtitle=page==Page.MODULES?GROUP_NAMES[selectedModuleGroup]+" modules and settings":PAGE_SUBTITLES[p];
        float titleY=hy+(hh-22*Ui.LH)/2;
        ui.text(title,hx+22,titleY,22,Ui.TEXT,true);
        float after=hx+22+ui.width(title,22,true)+16;
        float fw=Math.min(310,hw*.36f),fx=hx+hw-16-fw;
        float limit=searchable?fx-20:hx+hw-150;
        if(after+40<limit) {
            g.fill(after,hy+17,1,22,Ui.BORDER_HI);
            ui.clipped(subtitle,after+14,hy+(hh-14*Ui.LH)/2,limit-after-20,14,Ui.MUTED,false);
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
        float progress=ui.motion?Math.clamp((now-pageStarted)/230_000_000f,0f,1f):1;
        float slide=Math.round(14*(float)Math.pow(1-progress,3));
        if(progress<1) ui.busy=true;
        ui.viewport(bx+1,by+1,bw-2,bh-2);
        float ox=bx+pad,oy=by+pad-scroll+slide;
        ui.origin(ox,oy);
        float cw=bw-pad*2-6;
        float bottom=switch(page) {
            case PROFILE -> profile(cw);
            case MODULES -> modules(cw,now);
            case WEBHOOKS -> webhooks(cw);
            case SETTINGS -> settings(cw);
            case SKILL_XP -> skillPage(cw);
            case FORGE_APP -> forgeApp(cw);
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
    private float skillPage(float w) {
        String[] periods={"This session","Today","Last 7 days","Last 30 days","All time"};
        float y=0;
        ui.card(0,y,w,118,16,Ui.CARD,Ui.BORDER);
        ui.caps("Total tracked XP",20,y+16,Ui.ACCENT);
        ui.clipped(SkillTracker.format(SkillTracker.total(skillPeriod)),20,y+38,w-40,28,Ui.TEXT,true);
        ui.text("Gains seen in your action bar on this client",20,y+76,13,Ui.MUTED,false);
        ui.text("Numbers may be inaccurate and may not reflect your actual XP gains.",20,y+94,12,Ui.DIM,false);
        y+=132;
        float gap=8, bw=(w-gap*4)/5;
        for(int i=0;i<periods.length;i++) {
            int choice=i;
            ui.button("xpPeriod"+i,i*(bw+gap),y,bw,36,periods[i],
                i==skillPeriod?Ui.Kind.PRIMARY:Ui.Kind.SECONDARY,false,()->{
                    skillPeriod=choice;scroll=targetScroll=0;revision++;
                });
        }
        y+=54;
        ui.text("Skill breakdown",0,y,19,Ui.TEXT,true);y+=34;
        double peak=1;
        for(String skill:SkillTracker.SKILLS) peak=Math.max(peak,SkillTracker.xp(skill,skillPeriod));
        int cols=w>=760?2:1;
        float cw=(w-(cols-1)*12)/cols;
        for(int i=0;i<SkillTracker.SKILLS.size();i++) {
            String skill=SkillTracker.SKILLS.get(i);
            float x=(i%cols)*(cw+12), yy=y+(i/cols)*76;
            double value=SkillTracker.xp(skill,skillPeriod);
            ui.card(x,yy,cw,64,12,Ui.CARD,Ui.BORDER);
            ui.text(skill,x+14,yy+10,15,Ui.TEXT,true);
            ui.right(SkillTracker.format(value)+" XP",x+cw-14,yy+11,13,Ui.MUTED,false);
            g.round(x+14,yy+42,cw-28,5,2.5f,Ui.BORDER);
            if(value>0) g.gradientH(x+14,yy+42,Math.max(3,(cw-28)*(float)(value/peak)),5,2.5f,Ui.ACCENT,Ui.ACCENT2);
        }
        return y+((SkillTracker.SKILLS.size()+cols-1)/cols)*76;
    }
    private float profile(float w) {
        float y=0;
        // Hero.
        float heroH=148;
        g.gradientH(0,y,w,heroH,16,Ui.mix(Ui.CARD,Ui.ACCENT,.24f),Ui.mix(Ui.CARD,Ui.ACCENT2,.15f));
        g.clip(0,y,w,heroH);
        for(int i=0;i<4;i++) g.arc(w-96,y+heroH/2,50+i*34,49+i*34,0,360,Ui.alpha(0xffffff,.05f-i*.009f));
        g.unclip();
        g.stroke(0,y,w,heroH,16,1,Ui.alpha(Ui.ACCENT,.38f));
        if(minecraft.player==null) ui.icon("user",52,y+52,44,Ui.MUTED);
        else profileFace=new Face(ui.offX+34,ui.offY+y+34,80,ui.viewTop(),ui.viewBottom());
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
        String[] values={duration(UnsClient.STATS.seconds),Long.toString(UnsClient.STATS.starts),"Soon!",SkillTracker.format(SkillTracker.total(4))};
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
            if(i==3) ui.hit(x,yy,tw,80,()->go(Page.SKILL_XP));
        }
        int tileRows=(4+cols-1)/cols;
        ui.wrap("EXP gained numbers may be inaccurate and may not reflect your actual XP gains.",
            0,y+tileRows*92,w,12,Ui.DIM,14,2);
        y+=tileRows*92+34;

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
        "","Location tracker","Commissions Markers","Emissary Markers","Fetchur Solver",
        "Puzzler Solver","Commission HUD","Powder HUD","Crystal Hollows Minimap","Auto Clicker",
        "Experimentation Solver","Block Breaking Particles","Ghost Outline","Fancy Bars",
        "Item Rarity","Hide Player in Third Person","Ability Ready","Custom Glow","Freelook","Hide Player Fire","Slayer Assist","Rare Drop Alerts",
        "Ability Cooldown HUD","Event Alerts","Forge Reminder","Fire Sale Alerts","","Fuel Notifications","Zealot Outline","Hide XP Balls","","Sack Notifications","Completed Commission","Sack Value","Party Assist","Copy Message","Metal Detector Solver","Item Search","Commission Highlight","Fishing Timer","Storage Preview","Treasure Chest Solver","Pet Display","Quick Fish","Grab Crafted Items from Sacks","Drill Lore Cleanup","HOTM Helper","Custom Profit Tracker","Crafting Helper","Secret Stuff","Forge Timer","Hide Enchant Descriptions","Player Glow","Zoom","Fullbright","Viewmodel","Custom Hotbar","Custom Chat","Custom Font","Run Overview","Custom Outline","Programmable Farmer","Red Sand/Mycelium Farmer","Picture in Picture","Diana","Slot Swapping",
        "Dungeon Map",
        "Dungeon Secrets",
        "Room Puzzles",
        "Dungeon Mobs",
        "Dungeon Bosses",
        "Floor 7",
        "Dungeon Party",
        "Dungeon Loot",
        "Dungeon Extras",
        "Dungeon Info",
        "Wither Doors",
        "Star Mob Radar",
        "Star Mob Boxes",
        "Mimic Finder",
        "Party Stats",
        "Dungeon History",
        "Room Editor",
        "Kuudra",
        "Item Info",
        "Mining Spread Overlay",
        "Pickobulus Area",
        "Etherwarp Overlay",
        "Confirm Disconnect",
        "Command Keybinds",
        "Mouse Lock",
        "Sweep Overlay",
        "Tree Regrowth Timer",
        "Equipment Presets Reminder",
        "Foraging Session Tracker",
        "Chat Waypoints",
        "Rare-drop Collection Log",
        "Slayer Session Summary",
        "Fishing",
        "Scrollable Tooltips",
        "Rescue Solver",
        "Player Profile Viewer",
        "Glowing Enchants",
        "Navigation",
        "Vanquisher Tracker",
        "Auto Join SkyBlock",
        "Item Collection Log"
    };
    private static final String[] MODULE_DESCRIPTIONS={
        "",
        "Tracks time in recognized Hypixel SkyBlock locations.",
        "Shows landmarks for active mining commissions.",
        "Marks Dwarven Mines emissary locations.",
        "Displays Fetchur's answer in chat or as a drop card.",
        "Marks Puzzler's block and can show its coordinates in a drop card.",
        "Shows current commissions in a styled panel.",
        "Shows powder balances from the player list.",
        "Maps nearby terrain in the Crystal Hollows.",
        "Repeats left click while the bound key is held.",
        "Highlights Chronomatron, Ultrasequencer and Superpairs solutions.",
        "Shows block destruction particles in SkyBlock when enabled.",
        "Outlines Ghosts in the Dwarven Mines. Walls hide the outline.",
        "Shows Health, Mana, Vitality, Speed and Defence around the hotbar.",
        "Colors items in inventory, Ender Chest and backpacks.",
        "Hides your character in third-person view.",
        "Announces when a mining ability becomes available, optionally using a drop card.",
        "Highlights mobs through walls by name or mob type.",
        "Orbit the camera independently of your character.",
        "Hides burning player flames and the first-person fire overlay.",
        "Displays Slayer progress, boss highlights and encounter alerts.",
        "Shows rare drops, rewards, pets and crops with configurable filters.",
        "Shows items that are cooling down and their remaining time.",
        "Shows a card before scheduled SkyBlock events begin.",
        "Repeats configurable ready-slot reminders with clickable warp and Fred actions.",
        "Shows a card when new Fire Sale items become available.",
        "",
        "Shows a movable notification card at configured drill fuel levels.",
        "Outlines Zealots and Bruisers in The End. Walls hide the outline.",
        "Hides experience orbs from view without changing XP pickup.",
        "",
        "Sends chat notices when selected items are added to your sacks.",
        "Shows a customizable title when a commission completes.",
        "Shows item counts and NPC or Bazaar values in sack menus.",
        "Run a saved command one second after a party member sends a matching message.",
        "Hold Ctrl and left-click any line in chat to copy the whole message.",
        "Locate Mines of Divan treasure using the metal detector.",
        "Search your inventory and synced storage for items.",
        "Highlights completed commissions in the emissary menu.",
        "Shows how long your fishing bobber has been in the water.",
        "Preview and rename backpacks and Ender Chest pages, with saved names for each profile.",
        "Marks the lock-picking spot on Crystal Hollows treasure chests.",
        "Shows your equipped pet, level and XP progress in a movable HUD card.",
        "Reels in and recasts on fishing dings and tracks session catches. Disabled inside Kuudra; works on the Crimson Isle.",
        "Adds a clickable chat action after Supercrafting an item stored in your sacks.",
        "Condenses drill tooltip lore into installed tank, engine and upgrade module lines.",
        "Shows HOTM perk levels, total powder progress and upgrade costs in the menu.",
        "Tracks selected drops, their sell value and profit per hour.",
        "Shows recipe ingredients and owned amounts beside your inventory.",
        "...",
        "Shows synced Forge items with icons and live completion timers.",
        "Hides enchantment descriptions while keeping names, levels and colors. Enchanted books stay unchanged.",
        "Outlines selected player usernames through walls with a configurable color.",
        "Hold C to zoom; scroll to adjust magnification and release to restore normal view.",
        "Brightens dark areas without changing your saved brightness setting.",
        "Customize held-item and hand position, axis scale, rotation, swing timing and equip animations.",
        "A translucent rounded hotbar with a smoothly moving selected-slot outline.",
        "Animated chat panel with configurable history and a hold-to-peek key.",
        "Apply the selected font to default Minecraft text.",
        "Score, milestones, deaths, run splits and the next objective.",
        "Outlines visible mobs by name or mob type. Walls hide the outline.",
        "Hold attack and alternate between two lanes when both X and Z stop changing.",
        "Mine a looping route with a shovel and optional boosts.",
        "F11 toggles a floating preview on Windows or X11.",
        "Mythological creatures, Griffin burrows, nearest warp, party waypoints and profit.",
        "Pair inventory, hotbar or armor slots. Shift-click to swap their items.",
        "Scan rooms on entry, dim unvisited rooms and label the minimap.",
        "Secret waypoints, item hints, chimes, interaction history and sync.",
        "Ten room solvers, including Waterboard One Flow and Teleport Maze.",
        "Starred mobs, class glow, dangerous enemies and item visibility.",
        "Blood camp, Professor, Livid, Terracotta and clean boss endings.",
        "Terminals, devices, Goldor waypoints and live progress on F7 and M7.",
        "Party Finder filters, Spirit Leap, teammate health and party notices.",
        "Chest profit, Croesus, Kismet feathers, salvage and rare drops.",
        "Race routes, instance cooldowns, Architect notices and chat filters.",
        "Secrets, S+ target, deaths, crypts, score and Mimic in one panel.",
        "Highlight the next locked doors and view the route to Blood.",
        "Show starred enemies and minibosses on the dungeon map.",
        "Draw colored boxes around starred mobs in the world.",
        "Find the Mimic room on F6, F7, M6 and M7.",
        "Review observed clears, secrets, deaths and room visits by player.",
        "Save layouts, browse runs and compare floor statistics and graphs.",
        "Save new rooms, add signatures and manage personal room data.",
        "Larp Client Kuudra hitbox, supplies, Fresh Tools, crate priority, shop and loot helpers.",
        "Add Bazaar buy, Bazaar sell, NPC sell and museum donation status below item lore.",
        "Preview connected possible Mining Spread targets around the block you aim at.",
        "Preview which blocks Pickobulus is predicted to break using Larp Client's simulation.",
        "Larp Client's Etherwarp landing preview, validity checks and optional sound feedback.",
        "Ask for confirmation before leaving a server with the Disconnect button.",
        "Bind keys to run configured commands once per press.",
        "Toggle mouse-look with a configurable key. Resets when you change world.",
        "Preview connected logs your foraging Sweep is predicted to chop.",
        "Mark locally chopped trees with an estimated regrowth countdown.",
        "Remind you to equip your saved pet, armor and equipment for an activity.",
        "Track session wood gains, XP per hour and NPC or Bazaar sell value.",
        "Add clickable chat coordinate buttons and temporary, dismissible waypoints.",
        "Keep a profile-specific history of rare drops, their times and recorded sell values.",
        "Track bosses slain, average fight time, observed quest payments and Slayer drop value.",
        "Fill fishing hotspots with their observed particle colors and highlight the circle edge.",
        "Scroll long tooltips upward or downward without changing their native design.",
        "Larp Client's Crimson Isle Rescue Mission agent navigation and colored hostage parkour route.",
        "View player profiles, skills, inventories, pets, progression and more with Larp Client.",
        "Animate max-level enchantments with rainbow text and highlight the tier below in gold.",
        "Find NPCs and areas with /uns nav, then follow a curved route through the island.",
        "Shows the server's Vanquisher pity progress and kills remaining on the Crimson Isle.",
        "Automatically join SkyBlock after connecting to the Hypixel main lobby.",
        "A small fading list of item gains and losses, with colored names and no background."
    };
    private static final String[] MODULE_ICONS={"clock","pin","flag","user","search","cube","hud","bolt","map","cursor",
        "wand","sparkle","eye","bar","star","user","bell","target","eye","flame","sword","gem","clock","calendar","anvil","gem","bell","bolt","eye","eye","lock","bell","check","gem","user","layers","search","search","check","clock","cube","lock","star","fish","package","wrench","gem","bar","cube","star","anvil","layers","user","search","sparkle","wand","hud","bell","layers","clock","target","keyboard","map","hud","target","layers",
        "map",
        "pin",
        "wand",
        "target",
        "sword",
        "keyboard",
        "user",
        "package",
        "sparkle",
        "hud","lock","target","cube","search","user","bar","wrench","target","gem","layers","target","target","check","keyboard","lock","layers","clock","user","bar","pin","gem","sword","fish","layers","map","user","sparkle","map","target","pin","package"
    };
    // Card order follows how features are used together. IDs stay stable for saved settings.
    private static final int[][] MODULE_GROUPS={
        {101,105,37,40,33,48,103,34,89,35,95,88,93,1,42,106,96,98,39,94,54,11,49}, // General: storage, social, trackers, display
        {6,2,3,7,46,8},                     // Mining: commissions, progression, navigation
        {20,97,104,28,83},                          // Combat
        {47,44,45,18,90,15,9,43,61,62,64,65},              // Utility: inventory, camera, input
        {4,5,36,41,100,10},                  // Solvers: mining tasks, Rescue and experimentation
        {56,13,57,58,50,55,53,14,84,51,102,99,85,86,91,92,87,38,60,17,52,12,19,29,63}, // Visuals: HUD, view, items, highlights
        {32,16,22,27,24,21,31,23,25},       // Notifications: mining, drops, events
        DungeonTools.GROUPS,                 // Dungeons
        {37}                                // Custom
    };
    private static final String[] GROUP_NAMES={"General","Mining","Combat","Utility","Solvers","Visuals","Notifications","Dungeons","Custom"};
    private static final int[] GROUP_TINT={0xffa997ff,0xff53cbb7,0xffdf8067,0xfff4b663,0xffd18be4,0xff81a8d2,0xffa8bf79,0xffeb8c67,0xffa997ff};

    private boolean hasConfig(int i) {
        return i>=66 || i==2 || i==3 || i==4 || i==5 || i==6 || i==7 || i==8 || i==9 || i==10 || i==12 || i==13 || i==14 || i==15 || i==16 || i==17 || i==18 || i==20 || i==21 || i==22 || i==23 || i==24 || i==25 || i==27 || i==28 || i==31 || i==32 || i==33 || i==34 || i==36 || i==37 || i==39 || i==40 || i==41 || i==42 || i==43 || i==45 || i==46 || i==47 || i==48 || i==49 || i==50 || i==52 || i==53 || i==55 || i==56 || i==57 || i==58 || i==59 || i==60 || i==61 || i==62 || i==64 || i==65;
    }
    private float modules(float w,long now) {
        float gap=12,minCard=252;
        int cols=Math.max(1,(int)((w+gap)/(minCard+gap)));
        float cardW=(w-gap*(cols-1))/cols,cardH=138;
        List<Integer> visible=new ArrayList<>();
        for(int group=0;group<MODULE_GROUPS.length;group++) {
            if(query.isBlank() && group!=selectedModuleGroup) continue;
            for(int index:MODULE_GROUPS[group]) if(!MODULE_NAMES[index].isBlank() && !visible.contains(index))
                if(matches(MODULE_NAMES[index]+" "+MODULE_DESCRIPTIONS[index]+" "+GROUP_NAMES[group])) visible.add(index);
        }
        float y=0;
        if(visible.isEmpty()) {
            float cy=40;
            ui.iconTile(w/2-30,cy,60,"search",Ui.ACCENT,true);
            ui.center("No modules match \""+ui.fit(query,16,true,w-120)+"\"",w/2,cy+78,16,Ui.TEXT,true);
            ui.center("Try a different name or clear the search.",w/2,cy+104,13,Ui.MUTED,false);
            ui.button("clearSearch",w/2-60,cy+136,120,36,"Clear search",Ui.Kind.SECONDARY,false,()->{query="";scroll=0;targetScroll=0;});
            return cy+190;
        }
        int enabled=0;
        for(int index:visible) if(moduleEnabled(index)) enabled++;
        ui.caps("AVAILABLE MODULES",0,5,Ui.ACCENT);
        String count=enabled+" of "+visible.size()+" enabled";
        ui.chip(w-ui.capsWidth(count)-18,0,count,GROUP_TINT[selectedModuleGroup]);
        y=36;
        int rows=(visible.size()+cols-1)/cols;
        for(int n=0;n<visible.size();n++) {
            float t=ui.motion?Math.clamp((now-pageStarted-Math.min(6,n)*18_000_000L)/190_000_000f,0f,1f):1;
            float lift=Math.round(10*(1-t)*(1-t));
            float cx=(n%cols)*(cardW+gap),cy=y+(n/cols)*(cardH+gap)+lift;
            if(ui.visible(cx,cy-2,cardW,cardH+2))
                moduleCard(visible.get(n),cx,cy,cardW,cardH,GROUP_TINT[selectedModuleGroup]);
        }
        y+=rows*(cardH+gap);
        return y;
    }
    private void moduleCard(int index,float x,float y,float w,float h,int tint) {
        boolean on=moduleEnabled(index);
        float hv=ui.hover("mod"+index,x,y,w,h);
        if(ui.motion) y-=Math.round(hv*2);
        float enabled=ui.anim("on"+index,on?1:0,12);
        g.round(x,y,w,h,14,Ui.mix(Ui.mix(Ui.CARD,tint,.04f*enabled),Ui.CARD_HI,hv));
        g.stroke(x,y,w,h,14,1,Ui.mix(Ui.mix(Ui.BORDER,tint,.42f*enabled),Ui.BORDER_HI,hv*.7f));
        if(enabled>.01f) g.round(x+18,y,Math.round(30*enabled),2.4f,1.2f,tint);
        ui.iconTile(x+14,y+16,36,MODULE_ICONS[index],tint,on);
        boolean cfg=hasConfig(index);
        float titleW=w-60-14-(cfg?32:0);
        if(index==62 && ui.width(MODULE_NAMES[index],15,true)>titleW) {
            ui.text("Red Sand/Mycelium",x+60,y+15,13.5f,Ui.TEXT,true);
            ui.text("Farmer",x+60,y+33,13.5f,Ui.TEXT,true);
        } else ui.clipped(MODULE_NAMES[index],x+60,y+16+(36-15*Ui.LH)/2,titleW,15,Ui.TEXT,true);
        ui.wrap(MODULE_DESCRIPTIONS[index],x+16,y+60,w-32,12.5f,Ui.MUTED,16.5f,2);
        float fy=y+h-14-22;
        if(index==26) {
            ui.text("Coming soon",x+16,fy+(22-12*Ui.LH)/2,12,Ui.DIM,true);
        } else {
            ui.dot(x+20,fy+11,3.2f,on?Ui.OK:Ui.DIM);
            ui.text(on?"Enabled":"Disabled",x+30,fy+(22-12*Ui.LH)/2,12,on?Ui.mix(Ui.MUTED,Ui.OK,.5f):Ui.DIM,true);
            ui.switchVisual("mod"+index,x+w-16-40,fy,on);
        }
        if(index!=26) ui.hit(x,y,w,h,()->toggleModule(index));
        if(cfg) {
            float gx=x+w-14-26,gy=y+17;
            float gh=ui.hover("gear"+index,gx,gy,26,34);
            g.round(gx,gy,26,34,8,Ui.alpha(0xffffff,.07f*gh));
            ui.icon("gear",gx+4,gy+9,18,Ui.mix(Ui.DIM,Ui.TEXT,gh));
            ui.hit(gx-2,gy,30,34,()->openDialog(index));
        }
    }
    private void toggleModule(int index) {
        if(DungeonTools.isModule(index)) DungeonTools.toggle(index);
        else switch(index) {
            case 87 -> UnsClient.STATS.setFlag("etherwarpOverlay",!EtherwarpOverlay.enabled());
            case 88 -> UnsClient.STATS.setFlag("confirmDisconnect",!moduleEnabled(index));
            case 89 -> UnsClient.STATS.setFlag("commandShortcuts",!CommandKeybinds.enabled());
            case 90 -> UnsClient.STATS.setFlag("mouseLock",!MouseLock.enabled());
            case 91 -> UnsClient.STATS.setFlag("sweepOverlay",!SweepOverlay.enabled());
            case 92 -> UnsClient.STATS.setFlag("treeRegrowth",!TreeRegrowth.enabled());
            case 93 -> UnsClient.STATS.setFlag("equipmentReminders",!EquipmentReminders.enabled());
            case 94 -> {UnsClient.STATS.setFlag("foragingTracker",!ForagingTracker.enabled());ForagingTracker.reset();}
            case 95 -> {UnsClient.STATS.setFlag("chatWaypoints",!ChatWaypoints.enabled());ChatWaypoints.clear(false);}
            case 96 -> UnsClient.STATS.setFlag("rareDropLog",!RareDropLog.enabled());
            case 97 -> {UnsClient.STATS.setFlag("slayerSessionSummary",!SlayerSessionSummary.enabled());SlayerSessionSummary.reset();}
            case 98 -> {UnsClient.STATS.setFlag("fishingHelpers",!FishingHotspots.enabled());FishingHotspots.clear();}
            case 99 -> UnsClient.STATS.setFlag("tooltipScrolling",!TooltipScroll.enabled());
            case 100 -> {UnsClient.STATS.setFlag("rescueSolver",!RescueSolver.enabled());RescueSolver.reset();}
            case 101 -> UnsClient.STATS.setFlag("playerProfileViewer",!PlayerProfileViewer.enabled());
            case 102 -> UnsClient.STATS.setFlag("glowingEnchants",!GlowingEnchants.enabled());
            case 103 -> {UnsClient.STATS.setFlag("navigation",!Navigation.enabled());Navigation.stop(false);}
            case 104 -> UnsClient.STATS.setFlag("vanquisherTracker",!VanquisherTracker.enabled());
            case 105 -> UnsClient.STATS.setFlag("autoJoinSkyblock",!AutoJoinSkyblock.enabled());
            case 106 -> {UnsClient.STATS.setFlag("itemCollectionLog",!ItemCollectionLog.enabled());ItemCollectionLog.reset();}
            case 85 -> UnsClient.STATS.setFlag("miningSpreadOverlay",!MiningAreaOverlays.spreadEnabled());
            case 86 -> UnsClient.STATS.setFlag("pickobulusArea",!MiningAreaOverlays.pickobulusEnabled());
            case 84 -> UnsClient.STATS.setFlag("itemPriceTooltips",!ItemInfoTooltips.enabled());
            case 83 -> UnsClient.STATS.setFlag("kuudra",!KuudraTools.enabled());

            case 0 -> {return;}
            case 1 -> UnsClient.STATS.trackLocations=!UnsClient.STATS.trackLocations;
            case 2 -> UnsClient.STATS.commissionMarkers=!UnsClient.STATS.commissionMarkers;
            case 9 -> UnsClient.STATS.toggleAutoClick();
            case 10,11,13,14 -> {
                String key=switch(index) {
                    case 10 -> "experiments";
                    case 11 -> "particles";
                    case 13 -> "bars";
                    default -> "rarity";
                };
                UnsClient.STATS.setFlag(key,!moduleEnabled(index));
            }
            case 15,16 -> UnsClient.STATS.setFlag(index==15?"hideThirdPerson":"abilityReady",!moduleEnabled(index));
            case 12,17,28,60 -> UnsClient.STATS.setFlag(EntityGlow.module(index).enabledKey,!moduleEnabled(index));
            case 18 -> Freelook.toggle();
            case 19 -> UnsClient.STATS.setFlag("hidePlayerFire",!moduleEnabled(index));
            case 20 -> UnsClient.STATS.setFlag("slayer",!moduleEnabled(index));
            case 21 -> UnsClient.STATS.setFlag("dropAlerts",!moduleEnabled(index));
            case 22 -> UnsClient.STATS.setFlag("abilityCooldownHud",!moduleEnabled(index));
            case 23 -> UnsClient.STATS.setFlag("eventAlerts",!moduleEnabled(index));
            case 24 -> UnsClient.STATS.setFlag("forgeAlerts",!moduleEnabled(index));
            case 25 -> UnsClient.STATS.setFlag("fireSaleAlerts",!moduleEnabled(index));
            case 26 -> { }
            case 27 -> UnsClient.STATS.setFlag("fuelNotifications",!moduleEnabled(index));
            case 31 -> UnsClient.STATS.setFlag("sackNotifications",!moduleEnabled(index));
            case 32 -> UnsClient.STATS.setFlag("completedCommission",!moduleEnabled(index));
            case 33 -> UnsClient.STATS.setFlag("sackValue",!moduleEnabled(index));
            case 34 -> {
                UnsClient.STATS.setFlag("partyAssist",!moduleEnabled(index));
                PartyAssist.cancel();
            }
            case 35 -> UnsClient.STATS.setFlag("copyMessage",!moduleEnabled(index));
            case 36 -> UnsClient.STATS.setFlag("metalDetectorSolver",!moduleEnabled(index));
            case 37 -> UnsClient.STATS.setFlag("itemSearch",!moduleEnabled(index));
            case 38 -> UnsClient.STATS.setFlag("commissionHighlight",!moduleEnabled(index));
            case 39 -> UnsClient.STATS.setFlag("fishingTimer",!moduleEnabled(index));
            case 40 -> UnsClient.STATS.setFlag("storagePreview",!moduleEnabled(index));
            case 41 -> UnsClient.STATS.setFlag("treasureChestSolver",!moduleEnabled(index));
            case 42 -> UnsClient.STATS.setFlag("petDisplay",!moduleEnabled(index));
            case 43 -> UnsClient.STATS.setFlag("quickFish",!moduleEnabled(index));
            case 44 -> UnsClient.STATS.setFlag("supercraftSackGrab",!moduleEnabled(index));
            case 45 -> UnsClient.STATS.setFlag("drillLoreCleanup",!moduleEnabled(index));
            case 46 -> UnsClient.STATS.setFlag("hotmHelper",!moduleEnabled(index));
            case 47 -> UnsClient.STATS.setFlag("profitTracker",!moduleEnabled(index));
            case 48 -> UnsClient.STATS.setFlag("craftHelper",!moduleEnabled(index));
            case 49 -> UnsClient.STATS.setFlag("secretStuff",!moduleEnabled(index));
            case 50 -> UnsClient.STATS.setFlag("forgeTimerHud",!moduleEnabled(index));
            case 51 -> UnsClient.STATS.setFlag("hideEnchantDescriptions",!moduleEnabled(index));
            case 52 -> UnsClient.STATS.setFlag("playerGlow",!moduleEnabled(index));
            case 53 -> UnsClient.STATS.setFlag("zoom",!moduleEnabled(index));
            case 54 -> UnsClient.STATS.setFlag("fullbright",!moduleEnabled(index));
            case 55 -> UnsClient.STATS.setFlag("heldItemVisuals",!moduleEnabled(index));
            case 56 -> UnsClient.STATS.setFlag("customHotbar",!moduleEnabled(index));
            case 57 -> { UnsClient.STATS.setFlag("customChat",!moduleEnabled(index)); CustomChat.refresh(); }
            case 58 -> { UnsClient.STATS.setFlag("customGameFont",!moduleEnabled(index)); CustomChat.refresh(); }
            case 61 -> ProgrammableFarmer.setEnabled(!ProgrammableFarmer.enabled());
            case 62 -> {
                UnsClient.STATS.setFlag("redSandFarmer",!RedSandFarmer.enabled());
                if(RedSandFarmer.enabled()) RedSandFarmer.route.load();
                else RedSandFarmer.stop();
            }
            case 65 -> UnsClient.STATS.setFlag("slotSwapping",!SlotSwapping.enabled());
            case 64 -> {
                UnsClient.STATS.setFlag("diana",!Diana.enabled());
                if(!Diana.enabled()) Diana.reset(true);
            }
            case 63 -> {
                UnsClient.STATS.setFlag("pictureInPicture",!PictureInPicture.enabled());
                if(!PictureInPicture.enabled()) PictureInPicture.interrupt();
            }
            case 29 -> UnsClient.STATS.setFlag("hideXpBalls",!moduleEnabled(index));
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

    private static String forgeDate(long milliseconds){
        if(milliseconds<=0)return "Not recorded yet";
        return java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm",Locale.getDefault()).withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(milliseconds));
    }
    private void confirmForgeUnpair(ForgeRelaySync.Device device){
        String title=device==null?"Unpair all phones?":"Unpair "+device.name()+"?";
        String detail=device==null?"All paired phones will lose relay access and Forge App uploads will stop. Saved plans stay on the phones.":"This phone will lose access to your relay data. Other paired phones remain connected. Offline reminders stop when the phone next refreshes.";
        minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(confirm->{
            minecraft.gui.setScreen(this);forceRedraw=true;
            if(confirm){if(device==null)ForgeRelaySync.unlink();else ForgeRelaySync.unpairDevice(device.id());}
        },Component.literal(title),Component.literal(detail)));
    }
    private float forgeApp(float w){
        ForgeRelaySync.refreshStatus(false);idPrefix="forgeApp:";boxed=false;
        List<Row> rows=new ArrayList<>();
        rows.add(noteRow("Forge App",ForgeRelaySync.status(),"All known Forge, skills, materials, profile and HOTM data sync every 5 minutes and 5 seconds after closing a menu. Open Skills and unvisited storage pages once to read their data."));
        rows.add(infoRow("Minecraft account",playerName()));
        rows.add(infoRow("Last successful upload",forgeDate(ForgeRelaySync.lastUploadAt())));
        rows.add(actionRow("Pair a phone","Generate a single-use code valid for 10 minutes.","Pair",true,ForgeRelaySync::pair));
        String code=ForgeRelaySync.pairingCode();
        if(!code.isEmpty()){
            long seconds=Math.max(0,(ForgeRelaySync.pairingExpiresAt()-System.currentTimeMillis()+999)/1000);
            rows.add(actionRow(code,"One-time code · expires in "+seconds/60+"m "+seconds%60+"s","Copy code",false,()->minecraft.keyboardHandler.setClipboard(code)));
        }
        rows.add(actionRow("Force sync","Read and upload current Forge, skills, materials, profile and HOTM data now.","Sync now",true,ForgeRelaySync::forceSync));
        rows.add(actionRow("Re-pair","Generate a new code, then re-pair the phone in its settings.","Re-pair",false,ForgeRelaySync::pair));
        rows.add(actionRow("Refresh paired devices","Check which phones are connected to this Minecraft account.","Refresh",false,()->ForgeRelaySync.refreshStatus(true)));
        for(var device:ForgeRelaySync.devices()){
            rows.add(actionRow(device.name()+" · "+device.platform(),"Paired "+forgeDate(device.pairedAt()),"Unpair",false,()->confirmForgeUnpair(device)));
            if(device.lastSeenAt()>0)rows.add(infoRow("Last seen · "+device.name(),forgeDate(device.lastSeenAt())));
        }
        if(!ForgeRelaySync.devices().isEmpty() || ForgeRelaySync.enabled())
            rows.add(actionRow("Unpair all phones","Revoke every phone and stop uploads for this account.","Unpair all",false,()->confirmForgeUnpair(null)));
        if(!query.isBlank())rows.removeIf(row->!matches(row.keys));
        float height=70;for(var row:rows)height+=row.h;
        drawSection(0,0,w,height,new Section("Forge App","anvil",Ui.ACCENT,rows));return height;
    }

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
        int theme=UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length);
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
        rows.add(toggleRow("Smooth animations","Animate pages, cards and controls.",anim,()->UnsClient.STATS.setFlag("uiAnimations",!anim)));
        boolean remember=UnsClient.STATS.flag("rememberPage",true);
        rows.add(toggleRow("Remember last page","Reopen the dashboard where you left off.",remember,()->UnsClient.STATS.setFlag("rememberPage",!remember)));
        return rows;
    }
    private List<Row> hudRows() {
        List<Row> rows=new ArrayList<>();
        rows.add(choicesRow("Default HUD design","Used by every HUD set to follow the default.",new String[]{"Minecraft Light","Minecraft Dark","Clear Glass"},
            HudStyle.defaultDesign()-1,i->UnsClient.STATS.setOption("hudDesign",i+1)));
        rows.add(choicesRow("HUD font","In-game overlays.",new String[]{"Uns Client Font","Minecraft Font"},
            UnsClient.STATS.option("hudFont",1,2),i->UnsClient.STATS.setOption("hudFont",i)));
        rows.add(new Row(25,"The Client font may be a bit buggy!",(x,y,w,h)->{
            ui.icon("warning",x+18,y+3,16,0xffff5555);
            ui.clipped("The Client font may be a bit buggy!",x+40,y+3,w-58,12.5f,0xffff5555,false);
        }));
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
        for(int i=0;i<MODULE_NAMES.length;i++) if(!MODULE_NAMES[i].isBlank() && moduleEnabled(i)) on++;
        rows.add(actionRow("Modules",on+" of "+Arrays.stream(MODULE_NAMES).filter(n->!n.isBlank()).count()+" modules are turned on.","Manage",false,()->go(Page.MODULES)));
        rows.add(actionRow("Interface defaults","Reset theme, size and animation settings.","Reset",false,()->{
            UnsClient.STATS.setOption("uiTheme",Ui.DEFAULT_THEME);UnsClient.STATS.setOption("uiScale",1);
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
    private void dungeonRows(List<Row> rows,int index) {
        if(index==66) {
            rows.add(actionRow("Scan loaded rooms",DungeonHistory.location(),"Rescan",true,()->dungeonNotice=DungeonHistory.rescan()));
            rows.add(actionRow("Floor layout","Inspect the current or latest scanned map.","View map",false,()->dungeonNotice=DungeonHistory.preview(this,false)));
        }
        if(index==67) markerRows(rows);
        if(index==72) rows.add(actionRow("Reparty",confirmReparty?"Disband and reinvite all online members?":"Re-form your party as leader.",
            confirmReparty?"Confirm":"Reparty",false,()->{
                if(!confirmReparty) {confirmReparty=true;return;}
                confirmReparty=false;
                dungeonNotice=dev.uns.client.dungeon.DungeonParty.reparty()==1?"Reinviting party members.":"Check party leadership and online members.";
            }));
        for(var o:DungeonTools.OPTIONS) if(o.group()==index) {
            rows.add(toggleRow(o.title(),o.detail(),o.enabled(),()->UnsClient.STATS.setFlag(o.key(),!o.enabled())));
        }
        switch(index) {
            case 59 -> {
                rows.add(dungeonSlider("cryptsThreshold","Crypt score threshold",250,100,300));
                for(int score:new int[]{270,300}) rows.add(textListRow("dungeons.message"+score,score+" message",
                    "Title and optional party message. Use [score].","",score+" Score Reached!"));
                rows.add(textListRow("dungeons.cryptMessage","Crypt message","Use [crypts] and [missing] for the counts.","","Missing [missing] crypts!"));
            }
            case 66 -> {
                if(UnsClient.peekRoomsKey!=null) rows.add(moduleKeyRow(UnsClient.peekRoomsKey,"Peek rooms","Hold to show room names and secrets."));
                rows.add(dungeonChoice("borderStyle","Map border","Solid","Rainbow"));
                rows.add(dungeonSlider("borderWidth","Border width",1,1,5));
                rows.add(dungeonSlider("borderSpeed","Rainbow cycles per minute",6,1,24));
                rows.add(dungeonSlider("headSize","Player head size",6,3,12));
                rows.add(dungeonSlider("ownArrowSize","Own arrow size",14,8,20));
                rows.add(dungeonChoice("checkStyle","Checkmarks","Regular","Vanilla"));
                rows.add(dungeonSlider("markScale","Checkmark size (%)",100,50,200));
                for(var entry:List.of("mapBackground Map background","borderColor Border color",
                    "trapColor Trap color","headBorderColor Head border")) {
                    String[] pair=entry.split(" ",2);
                    rows.add(dungeonTint(pair[0],pair[1]));
                    if(pair[0].endsWith("Background")) rows.add(dungeonSlider(pair[0]+"Alpha",pair[1]+" opacity (%)",70,0,100));
                }
                rows.add(dungeonSlider("mapSize","Map size in GUI pixels",128,64,240));
                rows.add(dungeonChoice("roomLabels","Room labels","Both","Name","Secrets"));
                rows.add(textListRow("dungeons.preview","Room preview","Enter part of a room name for a top-down preview.","","Example  Slime"));
                rows.add(actionRow("Preview room","Inspect a room outside a run.","Preview",false,()->
                    dev.uns.client.dungeon.DungeonManager.preview(this)));
            }
            case 67 -> {
                rows.add(dungeonChoice("waypointStyle","Secret markers","Box","Outline","Text"));
                rows.add(textListRow("dungeons.chime","Chime sound","Minecraft sound ID.","","entity.experience_orb.pickup"));
                rows.add(dungeonSlider("pitch","Chime pitch in tenths",10,5,20));
                rows.add(actionRow("Test chime","Preview the selected sound.","Play",false,dev.uns.client.dungeon.DungeonManager::chime));
                for(String k:List.of("chest","trapped","locked","wither","lever"))
                    rows.add(colorRow(k.substring(0,1).toUpperCase(Locale.ROOT)+k.substring(1)+" color","dungeons.clicked."+k,
                        switch(k){case "locked"->2;case "wither"->8;case "lever"->1;default->5;}));
            }
            case 69 -> {
                rows.add(colorRow("Starred mob color","dungeons.starColor",1));
                rows.add(colorRow("Fel color","dungeons.felColor",8));
            }
            case 70 -> {
                rows.add(colorRow("Livid color","dungeons.lividColor",2));
                rows.add(textListRow("dungeons.lividText","Livid message","Use [name] and [color].","","[color] · [name]"));
            }
            case 71 -> rows.add(dungeonChoice("goldorStyle","Goldor markers","Box","Outline","Text"));
            case 72 -> {
                rows.add(textListRow("dungeons.partyFilter","Party filter","Highlight a matching floor, class or note.","","Example  F7"));
                rows.add(dungeonSlider("partyLevelMin","Minimum class level",0,0,50));
                for(String name:List.of("Mimic","Prince","Bat"))
                    rows.add(textListRow("dungeons.message"+name,name+" message","Optional party announcement.","",name+" dead!"));
                rows.add(textListRow("dungeons.leapMessage","Leap message","Use [name] for the selected player.","","Leaped to [name]!"));
                rows.add(textListRow("dungeons.lowSound","Low health sound","Minecraft sound ID.","","block.anvil.land"));
                rows.add(dungeonSlider("lowRepeat","Low health alert repeats",5,1,10));
                rows.add(dungeonSlider("lowPitch","Low health pitch in tenths",10,5,20));
            }
            case 73 -> {
                rows.add(dungeonChoice("price","Bazaar pricing","Instant Sell","Instant Buy"));
                rows.add(dungeonSlider("neutral","Neutral threshold in thousands",1,0,100));
                rows.add(colorRow("Profit color","dungeons.profitColor",5));
                rows.add(colorRow("Loss color","dungeons.lossColor",2));
                rows.add(colorRow("Unknown price color","dungeons.unknownColor",1));
                rows.add(noteRow("Recolored dungeon items","Available in Options → Resource Packs.","Enable the optional pack to recolor dungeon items."));
            }
            case 74 -> {
                rows.add(dungeonChoice("race","Race route","Ruins","Mushroom","Core"));
                rows.add(dungeonChoice("mode","Race rules","Nothing","No abilities","No pearls","Any"));
                rows.add(dungeonChoice("return","Return route","One way","Return"));
                rows.add(dungeonSlider("lookAhead","Visible route points",3,1,12));
                rows.add(colorRow("Route color","dungeons.raceColor",4));
            }
            case DungeonTools.INFO -> {
                rows.add(dungeonChoice("infoPosition","Info panel","Under map","Separate","Split in boss"));
                rows.add(dungeonTint("infoBackground","Info background"));
                rows.add(dungeonSlider("infoBackgroundAlpha","Background opacity (%)",70,0,100));
            }
            case DungeonTools.DOORS -> {
                rows.add(dungeonSlider("doorsAhead","Closed doors ahead",2,0,10));
                rows.add(dungeonChoice("doorStyle","Door style","Outline","Fill","Both"));
                rows.add(dungeonTint("doorColor","Door highlight"));
                rows.add(dungeonTint("witherColor","Wither doors on map"));
                var route=DungeonHistory.doors();
                if(route.isEmpty()) rows.add(infoRow("Route to Blood","No locked doors detected on the loaded route."));
                int step=1;
                for(var door:route) rows.add(infoRow((step++)+" · "+door.name(),door.description()));
            }
            case DungeonTools.RADAR -> {
                rows.add(colorRow("Radar dots","dungeons.radarColor",1));
                rows.add(dungeonSlider("radarSize","Radar head size",6,3,12));
                rows.add(dungeonTint("radarBorderColor","Radar border"));
                rows.add(infoRow("Dungeon Map","Turning on the radar also enables the minimap."));
            }
            case DungeonTools.STAR_BOXES -> {
                rows.add(colorRow("Box color","dungeons.boxColor",1));
                rows.add(infoRow("Starred enemies","Use Star Mob Radar for map icons and Dungeon Mobs for glow."));
            }
            case DungeonTools.MIMIC -> {
                rows.add(infoRow("Mimic scan",DungeonHistory.mimicStatus()));
                rows.add(dungeonTint("mimicColor","Mimic room color"));
                rows.add(textListRow("dungeons.extraMimic","Mimic phrases","Other kill messages.","","Mimic gone, Mimic slain"));
                rows.add(infoRow("Party announcements","Enable Mimic message in Dungeon Party to share the kill."));
            }
            case DungeonTools.PARTY_STATS -> partyStatsRows(rows);
            case DungeonTools.HISTORY -> historyRows(rows);
            case DungeonTools.ROOM_EDITOR -> roomEditorRows(rows);
        }
        if(index==59 || index==66 || index==71 || index==DungeonTools.INFO)
            rows.add(actionRow("Position and size","Move and resize dungeon overlays.","HUD editor",false,this::openHudEditor));
    }
    private static final String[] ROOM_TYPES={"Normal","Rare","Puzzle","Trap","Champion","Fairy","Entrance","Blood"};
    private static final String[] HISTORY_FLOORS={"All floors","E","F1","F2","F3","F4","F5","F6","F7","M1","M2","M3","M4","M5","M6","M7"};
    private String dungeonNotice="",confirmRemove="",statsPlayer="";
    private boolean confirmReparty,showMarkers,statsRooms;

    private void resetDungeonDialog() {
        dungeonNotice=confirmRemove=statsPlayer="";
        confirmReparty=showMarkers=statsRooms=false;
    }
    private void historyRows(List<Row> rows) {
        int floor=DungeonTools.number("historyFloor",0,HISTORY_FLOORS.length);
        String selected=floor==0?"":HISTORY_FLOORS[floor];
        rows.add(stepSlider("dungeons.historyFloor","Floor","Filter saved runs and statistics.",0,HISTORY_FLOORS.length,i->HISTORY_FLOORS[i]));
        rows.add(actionRow("Saved layouts","Browse recorded runs, newest first.","Browse",true,
            ()->DungeonHistory.open(this,DungeonHistory.View.LAYOUTS,selected)));
        rows.add(actionRow("Room statistics","See averages and how often each room appears.","View stats",false,
            ()->DungeonHistory.open(this,DungeonHistory.View.ROOMS,selected)));
        rows.add(actionRow("Secret graph","Compare total secrets across complete scans.","View graph",false,
            ()->DungeonHistory.open(this,DungeonHistory.View.SECRETS,selected)));
        rows.add(actionRow("Current layout","View the current or most recent scan.","View map",false,
            ()->dungeonNotice=DungeonHistory.preview(this,false)));
        rows.add(actionRow("Import layout","Preview an IllegalMap layout from your clipboard.","Paste & view",false,
            ()->dungeonNotice=DungeonHistory.preview(this,true)));
    }
    private void partyStatsRows(List<Row> rows) {
        rows.add(choicesRow("Report","Current run",new String[]{"Players","Room visits"},statsRooms?1:0,i->{
            statsRooms=i==1;statsPlayer="";dScroll=dTarget=0;
        }));
        if(!statsRooms) {
            var players=DungeonHistory.players();
            if(players.isEmpty()) rows.add(infoRow("Party stats","Enable this module and start a run to collect player activity."));
            for(var player:players) rows.add(actionRow(player.name(),player.description(),"Visits",false,()->{
                statsPlayer=player.name();statsRooms=true;dScroll=dTarget=0;
            }));
            rows.add(noteRow("Observed activity","Clear credit is based on player positions when the room checkmark appears.",
                "A question mark means no secret finds were observed or shared."));
        } else {
            if(!statsPlayer.isEmpty()) rows.add(actionRow(statsPlayer,"Room times for this player.","All players",false,()->statsPlayer=""));
            var visits=DungeonHistory.visits(statsPlayer);
            if(visits.isEmpty()) rows.add(infoRow("Room visits","No rooms recorded yet."));
            for(var room:visits) rows.add(infoRow(room.name(),room.description()));
        }
    }
    private void roomEditorRows(List<Row> rows) {
        rows.add(infoRow("Current room",DungeonHistory.location()));
        rows.add(textListRow("dungeons.editorName","Room name","Spaces are supported.","","Example  Hidden Hall"));
        rows.add(stepSlider("dungeons.editorType","Room type","New room category.",0,ROOM_TYPES.length,i->ROOM_TYPES[i]));
        rows.add(dungeonSlider("editorSecrets","Secrets",0,0,99));
        rows.add(dungeonChoice("editorClear","Clear type","Mob","Miniboss"));
        rows.add(actionRow("New room","Save the room you are standing in.","Save room",true,()->saveRoom(false)));
        rows.add(actionRow("Additional signature","Match this room to the existing name above.","Add signature",false,()->saveRoom(true)));
        for(String name:DungeonCatalog.personalRooms()) {
            boolean confirm=confirmRemove.equals(name);
            rows.add(actionRow(name,confirm?"Remove personal data for this room?":"Personal room definition",confirm?"Confirm":"Remove",false,()->{
                if(!confirm) {confirmRemove=name;return;}
                confirmRemove="";dungeonNotice=DungeonCatalog.remove(name);
            }));
        }
    }
    private void saveRoom(boolean signature) {
        dungeonNotice=DungeonCatalog.saveRoom(DungeonTools.text("editorName",""),
            ROOM_TYPES[DungeonTools.number("editorType",0,ROOM_TYPES.length)],DungeonTools.number("editorSecrets",0,100),
            DungeonTools.number("editorClear",0,2)==1,signature);
        confirmRemove="";
    }
    private void markerRows(List<Row> rows) {
        rows.add(actionRow("Personal markers","Edit room pins and correct secret progress.",showMarkers?"Collapse":"Manage",false,()->showMarkers=!showMarkers));
        if(!showMarkers) return;
        rows.add(infoRow("Room coordinates",RoomCommands.coordinates()));
        rows.add(textListRow("dungeons.markerName","Marker name","Up to 64 characters.","","Example  Lever"));
        rows.add(textListRow("dungeons.markerCoords","Relative X Y Z","Blank uses target.","","Example  12 69 15"));
        rows.add(actionRow("Save marker","Save at the target block or relative position.","Save",true,
            ()->dungeonNotice=RoomCommands.pin(DungeonTools.text("markerCoords",""),DungeonTools.text("markerName",""))));
        rows.add(actionRow("Remove marker","Use the same position to remove a marker.","Remove",false,
            ()->dungeonNotice=RoomCommands.pin(DungeonTools.text("markerCoords",""),null)));
        rows.add(dungeonSlider("markerIndex","Secret number",1,1,99));
        rows.add(actionRow("Mark found","Hide the selected secret marker.","Found",false,
            ()->dungeonNotice=RoomCommands.progress(1+DungeonTools.number("markerIndex",0,99),true)));
        rows.add(actionRow("Mark missing","Show the selected secret again.","Missing",false,
            ()->dungeonNotice=RoomCommands.progress(1+DungeonTools.number("markerIndex",0,99),false)));
        rows.add(actionRow("Reset progress","Show all markers for this room.","Reset",false,
            ()->dungeonNotice=RoomCommands.progress(0,false)));
    }
    private Row dungeonTint(String key,String title) {
        String[] names={"Default","Black","White","Teal","Gold","Red","Green","Blue","Purple","Pink"};
        return stepSlider("dungeons."+key,title,"Map colors",0,names.length,i->names[i]);
    }
    private Row dungeonSlider(String key,String title,int initial,int min,int max) {
        return stepSlider("dungeons."+key,title,"Range "+min+"–"+max,initial-min,max-min+1,i->Integer.toString(i+min));
    }
    private Row dungeonChoice(String key,String title,String... values) {
        return choicesRow(title,"Select a mode.",values,DungeonTools.number(key,0,values.length),i->UnsClient.STATS.setOption("dungeons."+key,i));
    }
    private Row gameFontRow() {
        return choicesRow("Typeface","Shared by chat and hotbar.",CustomChat.FACE_NAMES,
            CustomChat.faceChoice(), choice->{
                UnsClient.STATS.setOption("customGameFontFace",choice);
                CustomChat.refresh();
            });
    }
    private Row colorRow(String label,String key,int fallback) {
        String[] names={"Mint","Amber","Red","Violet","Cyan","Lime","White","Follow default","Pink"};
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
                g.round(px,py,26,26,13,VisualFeatures.color(i)|0xff000000);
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
    private Row dropIgnoreRow() {
        return textListRow("dropIgnoreItems","Ignored items","Comma-separated names to ignore.","",
            "Example: Enchanted Book, Recombobulator 3000");
    }
    private Row textListRow(String key,String label,String detail,String fallback,String example) {
        return new Row(78,label+" "+detail+" "+example,(x,y,w,h)->{
            String id=idPrefix+"textList"+key;
            chrome(id,x,y,w,h,false);
            ui.text(label,x+18,y+8,15,Ui.TEXT,true);
            boolean editing=textEditing && textEditingKey.equals(key);
            ui.clipped(editing?"Edit, then apply.":detail,x+18,y+29,170,12.5f,Ui.MUTED,false);
            ui.clipped(example,x+18,y+49,Math.max(100,w-220),11.5f,Ui.DIM,false);
            float fx=x+200,by=y+22;
            if(editing) {
                float bw=84,fw=w-200-18-(bw*2+8)-10,ty=by+(34-13.5f*Ui.LH)/2;
                g.round(fx,by,fw,34,10,Ui.FIELD);
                g.stroke(fx,by,fw,34,10,1.6f,Ui.ACCENT);
                textInner=fw-24;
                int start=textVisibleStart();
                String shown=textDraft.substring(start);
                while(!shown.isEmpty() && ui.width(shown,13.5f,false)>textInner)
                    shown=shown.substring(0,shown.offsetByCodePoints(shown.length(),-1));
                if(textSelectAll && !shown.isEmpty())
                    g.round(fx+10,by+6,ui.width(shown,13.5f,false)+4,22,5,Ui.alpha(Ui.ACCENT,.3f));
                if(shown.isEmpty()) ui.clipped(key.startsWith("partyRule.")?(key.endsWith(".trigger")?"!warp":"/p warp"):
                    key.startsWith("dungeons.")?label+"...":key.equals("completedCommissionText")?"Enter title text...":key.endsWith("Types")?"Enter mob types...":"Enter comma-separated names...",fx+12,ty,textInner,13.5f,Ui.DIM,false);
                else ui.text(shown,fx+12,ty,13.5f,Ui.TEXT,false);
                if(((System.nanoTime()/530_000_000L)&1)==0) {
                    float caret=fx+12+ui.width(textDraft.substring(start,Math.min(textCursor,textDraft.length())),13.5f,false);
                    g.fill(caret,by+8,1.4f,18,Ui.ACCENT);
                }
                final float abs=fx+12+ui.offX;final int from=start;
                ui.hit(fx,by,fw,34,()->{
                    int pos=from;
                    while(pos<textDraft.length()) {
                        int next=textDraft.offsetByCodePoints(pos,1);
                        if(abs+ui.width(textDraft.substring(from,next),13.5f,false)>mx) break;
                        pos=next;
                    }
                    textCursor=pos;textSelectAll=false;
                });
                ui.button(id+"a",x+w-18-bw*2-8,by,bw,34,"Apply",Ui.Kind.PRIMARY,false,act(this::applyTextEdit));
                ui.button(id+"c",x+w-18-bw,by,bw,34,"Cancel",Ui.Kind.SECONDARY,false,act(this::endTextEdit));
            } else {
                String value=UnsClient.STATS.textOption(key,fallback);
                float bw=112;
                ui.clipped(value.isBlank()?"None":value,fx,by+(34-13*Ui.LH)/2,w-200-18-bw-12,13,Ui.MUTED,false);
                ui.button(id+"e",x+w-18-bw,by,bw,34,"Edit",Ui.Kind.SECONDARY,false,()->beginTextEdit(key,fallback));
            }
        });
    }

    // =====================================================================================
    // Module configuration dialog
    // =====================================================================================
    private void openDialog(int index) {
        resetDungeonDialog();
        partyEditor=-1;
        routeExpanded=false;soundList=false;confirmTrackerReset=0;
        if(index==62) RedSandFarmer.route.load();
        slayerLocationsExpanded=false;
        locationOffset=0;locationQuery="";
        if(index==47) {profitItemQuery="";profitItemOffset=0;cachedProfitItemChoices=List.of();}
        dialog=index;dScroll=dTarget=0;dialogPage=0;focusSearch(false);binding=false;
        ui.put("dialog",0);revision++;animationUntil=System.nanoTime()+300_000_000L;
    }
    private void closeDialog() {
        endTextEdit();autoBinding=false;freelookBinding=false;itemSearchBinding=false;zoomBinding=false;moduleBinding=null;dialog=-1;revision++;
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
        float tabs=dialog==20 || dialog==64?54:0;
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
            String[] names=dialog==64?new String[]{"General","Burrows","Warp","Sharing","Profit","Creatures","Trackers"}
                :new String[]{"Tracking","Indicators","Timers & chat","Audio & rewards","Extras","Color","Locations"};
            ui.segmented("dialogTabs"+dialog,dx+pad,dy+head+10,34,names,dialogPage,60,i->{
                endTextEdit();
                if(dialog==20 && i==LOCATION_PAGE) places=SlayerLocations.catalog(minecraft);
                moduleBinding=null;dialogPage=i;dScroll=dTarget=0;revision++;
            });
        }
        float ly=dy+head+tabs,lh=dh-head-tabs-foot;
        dMax=Math.max(0,contentH+26-lh);
        dTarget=Math.min(dTarget,dMax);dScroll=Math.min(dScroll,dMax);
        ui.viewport(dx+1,ly,dw-2,lh);
        float ox=dx+pad,oy=ly+10-dScroll;
        ui.origin(ox,oy);
        float ry=0;
        for(Row r:rows) {
            if(ui.visible(0,ry,dw-pad*2,r.h)) r.draw.draw(0,ry,dw-pad*2,r.h);
            ry+=r.h+gap;
        }
        ui.endOrigin(ox,oy);
        ui.endViewport();
        ui.scrollbar(dx+dw-9,ly+6,lh-12,dScroll,dMax);
        float fy=dy+dh-foot;
        g.fill(dx+1,fy,dw-2,1,Ui.BORDER);
        boolean notice=DungeonTools.isModule(dialog) && !dungeonNotice.isBlank();
        ui.icon(notice?"info":"check",dx+pad,fy+(foot-16)/2,16,notice?Ui.ACCENT2:Ui.OK);
        ui.clipped(notice?dungeonNotice:"Changes are saved automatically",dx+pad+24,fy+(foot-13*Ui.LH)/2,
            dw-pad*2-324,13,notice?Ui.TEXT:Ui.DIM,false);
        float bx=dx+dw-pad-120;
        ui.button("dlgDone",bx,fy+(foot-40)/2,120,40,"Done",Ui.Kind.PRIMARY,false,this::closeDialog);
        if(dialog!=8 && dialog!=26) {
            final int index=dialog;
            ui.button("dlgReset",bx-10-160,fy+(foot-40)/2,160,40,"Reset to defaults",Ui.Kind.SECONDARY,false,
                act(()->resetConfig(index)));
        }
    }

    private static final String[][][] SLAYER_PAGES={
        {{"hud","Slayer HUD","Show the active quest."},{"bossBar","Boss bar","Show the tracked boss's health."},
         {"bossBarBackground","Boss bar background","Show the panel behind the boss health bar."},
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
    private record ProfitItemChoice(String id,String name) {}
    private static final List<ProfitItemChoice> PROFIT_ITEM_CHOICES=List.of(
        new ProfitItemChoice("MITHRIL","Mithril"),
        new ProfitItemChoice("TITANIUM","Titanium"),
        new ProfitItemChoice("ENCHANTED_MITHRIL","Enchanted Mithril"),
        new ProfitItemChoice("ENCHANTED_TITANIUM","Enchanted Titanium"),
        new ProfitItemChoice("REFINED_MITHRIL","Refined Mithril"),
        new ProfitItemChoice("REFINED_TITANIUM","Refined Titanium"),
        new ProfitItemChoice("GEMSTONE_FINE_JADE","Fine Jade"),
        new ProfitItemChoice("GEMSTONE_FINE_AMBER","Fine Amber"),
        new ProfitItemChoice("GEMSTONE_FINE_AMETHYST","Fine Amethyst"),
        new ProfitItemChoice("GEMSTONE_FINE_SAPPHIRE","Fine Sapphire"),
        new ProfitItemChoice("GEMSTONE_FINE_TOPAZ","Fine Topaz"),
        new ProfitItemChoice("GEMSTONE_FINE_RUBY","Fine Ruby"),
        new ProfitItemChoice("SLUDGE_JUICE","Sludge Juice"),
        new ProfitItemChoice("GOBLIN_EGG","Goblin Egg"),
        new ProfitItemChoice("GLACITE_JEWEL","Glacite Jewel"),
        new ProfitItemChoice("GLACITE_POWDER","Glacite Powder"),
        new ProfitItemChoice("CORLEONITE","Corleonite"),
        new ProfitItemChoice("YOGGIE","Yoggie"),
        new ProfitItemChoice("SULPHUR","Sulphur"),
        new ProfitItemChoice("ENCHANTED_SULPHUR","Enchanted Sulphur"),
        new ProfitItemChoice("ENCHANTED_RED_SAND","Enchanted Red Sand"),
        new ProfitItemChoice("ENCHANTED_MYCELIUM","Enchanted Mycelium"),
        new ProfitItemChoice("TENTACLE_MEAT","Tentacle Meat"),
        new ProfitItemChoice("FOUL_FLESH","Foul Flesh"),
        new ProfitItemChoice("REVENANT_FLESH","Revenant Flesh"),
        new ProfitItemChoice("TARANTULA_WEB","Tarantula Web"),
        new ProfitItemChoice("WOLF_TOOTH","Wolf Tooth"),
        new ProfitItemChoice("ENDER_PEARL","Ender Pearl"),
        new ProfitItemChoice("SUMMONING_EYE","Summoning Eye"),
        new ProfitItemChoice("ENCHANTED_CARROT","Enchanted Carrot"),
        new ProfitItemChoice("ENCHANTED_POTATO","Enchanted Potato"),
        new ProfitItemChoice("ENCHANTED_WHEAT","Enchanted Wheat"),
        new ProfitItemChoice("ENCHANTED_MELON","Enchanted Melon"),
        new ProfitItemChoice("ENCHANTED_PUMPKIN","Enchanted Pumpkin"),
        new ProfitItemChoice("ENCHANTED_SUGAR_CANE","Enchanted Sugar Cane"),
        new ProfitItemChoice("ENCHANTED_NETHER_STALK","Enchanted Nether Wart"),
        new ProfitItemChoice("ENCHANTED_CACTUS","Enchanted Cactus"),
        new ProfitItemChoice("ENCHANTED_COCOA","Enchanted Cocoa Beans"),
        new ProfitItemChoice("ENCHANTED_BROWN_MUSHROOM","Enchanted Brown Mushroom"),
        new ProfitItemChoice("ENCHANTED_RED_MUSHROOM","Enchanted Red Mushroom"),
        new ProfitItemChoice("ENCHANTED_BONE","Enchanted Bone"),
        new ProfitItemChoice("ENCHANTED_STRING","Enchanted String"),
        new ProfitItemChoice("ENCHANTED_GUNPOWDER","Enchanted Gunpowder"),
        new ProfitItemChoice("ENCHANTED_ENDER_PEARL","Enchanted Ender Pearl"),
        new ProfitItemChoice("ENCHANTED_GOLD","Enchanted Gold"),
        new ProfitItemChoice("ENCHANTED_IRON","Enchanted Iron"),
        new ProfitItemChoice("ENCHANTED_DIAMOND","Enchanted Diamond"),
        new ProfitItemChoice("ENCHANTED_EMERALD","Enchanted Emerald"),
        new ProfitItemChoice("ENCHANTED_LAPIS_LAZULI","Enchanted Lapis Lazuli"),
        new ProfitItemChoice("ENCHANTED_REDSTONE","Enchanted Redstone"),
        new ProfitItemChoice("ENCHANTED_COAL","Enchanted Coal")
    );
    private static final Set<String> SLAYER_OFF_BY_DEFAULT=Set.of("miniName","callKill","hideMiniChat","hideShieldChat",
        "muteSpider","muteWolf","muteBlaze","muteEnderman");
    private Row slayerToggle(String key,String label,String detail) {
        boolean value=UnsClient.STATS.flag("slayer."+key,!SLAYER_OFF_BY_DEFAULT.contains(key));
        return toggleRow(label,detail,value,()->UnsClient.STATS.setFlag("slayer."+key,!value));
    }
    private Row locationDropdown() {
        return new Row(slayerLocationsExpanded?280:54,"SkyBlock locations",(x,y,w,h)->{
            chrome("places",x,y,w,h,false);
            int count=SlayerLocations.count();
            ui.icon("pin",x+16,y+17,18,Ui.ACCENT);
            ui.text(count+" selected",x+43,y+15,15,Ui.TEXT,true);
            if(slayerLocationsExpanded) {
                ui.button("clearPicks",x+w-250,y+10,92,32,"Clear all",Ui.Kind.GHOST,false,
                    act(()->SlayerLocations.clear(true)));
            }
            ui.button("pickPlaces",x+w-152,y+10,136,32,slayerLocationsExpanded?"Collapse":"Choose locations",
                Ui.Kind.SECONDARY,slayerLocationsExpanded,()->{
                    endTextEdit();
                    slayerLocationsExpanded=!slayerLocationsExpanded;
                    if(slayerLocationsExpanded) {
                        places=SlayerLocations.catalog(minecraft);
                        locationOffset=0;
                        locationQuery="";
                    }
                    revision++;
                });
            if(!slayerLocationsExpanded) return;

            boolean focused=textEditing && textEditingKey.equals("locationSearch");
            if(focused && !locationQuery.equals(textDraft)) {
                locationQuery=textDraft;
                locationOffset=0;
            }
            String query=locationQuery.toLowerCase(Locale.ROOT).strip();
            var filtered=places.stream().filter(place->place.name().toLowerCase(Locale.ROOT).contains(query)).toList();
            boolean custom=filtered.isEmpty() && !query.isBlank() && !query.contains("|") && query.length()<=64;
            if(custom) filtered=List.of(new SlayerLocations.Place(locationQuery.strip(),false));
            float sx=x+14,sy=y+51,sw=w-238;
            g.round(sx,sy,sw,32,8,Ui.FIELD);
            g.stroke(sx,sy,sw,32,8,1,focused?Ui.ACCENT:Ui.BORDER);
            ui.icon("search",sx+9,sy+8,16,Ui.MUTED);
            String placeholder="Search islands and areas, or type a new area";
            float tx=sx+33;
            if(focused) {
                textInner=sw-72;
                int start=textVisibleStart();
                String visible=textDraft.substring(start);
                if(textSelectAll) g.round(tx-2,sy+5,Math.min(textInner,ui.width(visible,13.5f,false))+4,22,4,Ui.alpha(Ui.ACCENT,.25f));
                ui.clipped(textDraft.isEmpty()?placeholder:visible,tx,sy+6,textInner,13.5f,textDraft.isEmpty()?Ui.DIM:Ui.TEXT,false);
                if(((System.nanoTime()/530_000_000L)&1)==0)
                    g.fill(tx+ui.width(textDraft.substring(start,textCursor),13.5f,false),sy+7,1.5f,18,Ui.ACCENT);
            } else ui.clipped(locationQuery.isEmpty()?placeholder:locationQuery,tx,sy+6,sw-72,13.5f,
                locationQuery.isEmpty()?Ui.DIM:Ui.TEXT,false);
            ui.hit(sx,sy,sw-32,32,()->beginTextEdit("locationSearch",locationQuery));
            if(!locationQuery.isEmpty()) {
                ui.icon("close",sx+sw-24,sy+9,14,Ui.MUTED);
                ui.hit(sx+sw-32,sy,32,32,()->{
                    locationQuery="";locationOffset=0;
                    beginTextEdit("locationSearch","");
                });
            }
            int size=filtered.size();
            locationMax=Math.max(0,(size-11)/2*2);
            locationOffset=Math.min(locationOffset,locationMax);
            int end=Math.min(locationOffset+12,size);
            ui.center(size==0?"No matches":(locationOffset+1)+"–"+end+" of "+size,x+w-156,sy+7,12,Ui.MUTED,false);
            ui.button("placesPrev",x+w-94,sy,36,32,"<",Ui.Kind.SECONDARY,false,()->{
                locationOffset=Math.max(0,locationOffset-12);revision++;
            });
            ui.button("placesNext",x+w-52,sy,36,32,">",Ui.Kind.SECONDARY,false,()->{
                locationOffset=Math.min(locationMax,locationOffset+12);revision++;
            });
            float cell=(w-32)/2;
            for(int i=locationOffset;i<end;i++) {
                var place=filtered.get(i);
                boolean selected=SlayerLocations.selected(place);
                float px=x+12+(i%2)*(cell+8),py=y+90+((i-locationOffset)/2)*31;
                int tint=selected?Ui.ACCENT:Ui.MUTED;
                boolean hover=ui.hovered(px,py,cell,29);
                g.round(px,py,cell,29,7,Ui.alpha(selected?Ui.ACCENT:Ui.TEXT,selected?(hover?.2f:.12f):(hover?.08f:.025f)));
                g.stroke(px+9,py+7,15,15,4,1.2f,selected?tint:Ui.DIM);
                if(selected) ui.icon("check",px+9,py+7,15,tint);
                ui.clipped(place.name(),px+34,py+5,cell-102,13,Ui.TEXT,selected);
                ui.right(custom?"Custom":place.island()?"Island":"Area",px+cell-11,py+6,12,tint,false);
                ui.hit(px,py,cell,29,act(()->{
                    SlayerLocations.toggle(place);
                    if(custom) places=SlayerLocations.catalog(minecraft);
                }));
            }
        });
    }

    private void addGlowPlayer() {
        String name=textEditing && textEditingKey.equals("playerGlowAdd")?textDraft:playerGlowDraft;
        int before=PlayerGlow.names().size();
        PlayerGlow.add(name);
        if(PlayerGlow.names().size()>before) {
            playerGlowDraft="";endTextEdit();playerGlowExpanded=true;
            playerGlowOffset=(PlayerGlow.names().size()-1)/6*6;
        }
        revision++;
    }
    private Row playerGlowAddRow() {
        return new Row(78,"Add player username",(x,y,w,h)->{
            chrome("playerGlowAdd",x,y,w,h,false);
            ui.text("Add player",x+18,y+9,15,Ui.TEXT,true);
            boolean focused=textEditing && textEditingKey.equals("playerGlowAdd");
            if(focused) playerGlowDraft=textDraft;
            float fx=x+18,fy=y+34,fw=w-132;
            g.round(fx,fy,fw,32,8,Ui.FIELD);
            g.stroke(fx,fy,fw,32,8,1,focused?Ui.ACCENT:Ui.BORDER);
            textInner=fw-24;
            String shown=focused?textDraft.substring(textVisibleStart()):playerGlowDraft;
            ui.clipped(shown.isEmpty()?"Player username...":shown,fx+12,fy+6,fw-24,13.5f,shown.isEmpty()?Ui.DIM:Ui.TEXT,false);
            if(focused && ((System.nanoTime()/530_000_000L)&1)==0) {
                int start=textVisibleStart();
                float caret=Math.min(fw-12,12+ui.width(textDraft.substring(start,textCursor),13.5f,false));
                g.fill(fx+caret,fy+7,1.4f,17,Ui.ACCENT);
            }
            ui.hit(fx,fy,fw,32,()->beginTextEdit("playerGlowAdd",playerGlowDraft));
            ui.button("addGlowPlayer",x+w-104,fy,86,32,"Add",Ui.Kind.PRIMARY,false,act(this::addGlowPlayer));
        });
    }
    private Row playerGlowList() {
        var names=PlayerGlow.names();int count=Math.min(6,Math.max(1,names.size()));
        return new Row(playerGlowExpanded?64+count*64+32:64,"Player Glow numbered player list remove color",(x,y,w,h)->{
            chrome("playerGlowList",x,y,w,h,false);
            ui.text("Tracked players",x+18,y+13,15,Ui.TEXT,true);
            ui.text(names.size()+" player(s)",x+18,y+36,12,Ui.MUTED,false);
            ui.button("playerGlowExpand",x+w-190,y+14,172,34,"Manage players  v",Ui.Kind.SECONDARY,playerGlowExpanded,
                ()->{playerGlowExpanded=!playerGlowExpanded;revision++;});
            if(!playerGlowExpanded) return;
            int max=names.isEmpty()?0:(names.size()-1)/6*6;
            playerGlowOffset=Math.min(playerGlowOffset,max);
            int end=Math.min(names.size(),playerGlowOffset+6);
            for(int i=playerGlowOffset;i<end;i++) {
                String name=names.get(i);float py=y+64+(i-playerGlowOffset)*64;
                g.round(x+12,py,w-24,61,6,Ui.alpha(Ui.ACCENT,.08f));
                int selectedColor=PlayerGlow.colorIndex(name);
                ui.text((i+1)+". "+name,x+22,py+5,13.5f,VisualFeatures.color(selectedColor),false);
                for(int c=0;c<VisualFeatures.PALETTE.length;c++) {
                    float cx=x+22+c*28,cy=py+32;
                    g.round(cx,cy,19,19,9.5f,VisualFeatures.color(c)|0xff000000);
                    if(c==selectedColor) g.stroke(cx-2,cy-2,23,23,11.5f,1.5f,Ui.TEXT);
                    final int choice=c;
                    ui.hit(cx-2,cy-2,23,23,act(()->UnsClient.STATS.setOption(PlayerGlow.colorKey(name),choice)));
                }
                float bx=x+w-44;float hover=ui.hover("removeGlow"+name,bx,py+3,24,23);
                g.round(bx,py+3,24,23,5,Ui.alpha(Ui.BAD,.08f+hover*.18f));
                ui.icon("close",bx+5,py+7,14,Ui.BAD);
                ui.hit(bx,py+3,24,23,act(()->PlayerGlow.remove(name)));
            }
            if(names.isEmpty()) ui.text("Add names above or use /uns glow add <name>",x+20,y+72,13,Ui.MUTED,false);
            if(names.size()>6) {
                profitPageArrow("glowPrev",x+w-72,y+h-28,true,playerGlowOffset>0,()->{playerGlowOffset-=6;revision++;});
                profitPageArrow("glowNext",x+w-42,y+h-28,false,playerGlowOffset<max,()->{playerGlowOffset+=6;revision++;});
            }
        });
    }

    private Row eventPicker() {
        return new Row(300,"Events choose notifications checklist search",(x,y,w,h)->{
            chrome("eventPicker",x,y,w,h,false);
            boolean focused=textEditing && textEditingKey.equals("eventPickerSearch");
            if(focused && !eventQuery.equals(textDraft)) {eventQuery=textDraft;eventOffset=0;}
            var all=EventAlerts.choices();
            var filtered=all.stream().filter(name->name.toLowerCase(Locale.ROOT).contains(eventQuery.strip().toLowerCase(Locale.ROOT))).toList();
            ui.text("Events to notify",x+18,y+13,15,Ui.TEXT,true);
            long selected=all.stream().filter(EventAlerts::selected).count();
            ui.clipped(selected+" / "+all.size()+" selected",x+190,y+15,w-400,12,Ui.MUTED,false);
            ui.button("eventAll",x+w-174,y+8,74,30,"All",Ui.Kind.SECONDARY,false,act(()->EventAlerts.selectAll(true)));
            ui.button("eventNone",x+w-92,y+8,74,30,"None",Ui.Kind.SECONDARY,false,act(()->EventAlerts.selectAll(false)));
            float sx=x+16,sy=y+46,sw=w-32;
            g.round(sx,sy,sw,32,8,Ui.FIELD);g.stroke(sx,sy,sw,32,8,1,focused?Ui.ACCENT:Ui.BORDER);
            ui.icon("search",sx+9,sy+8,16,Ui.MUTED);
            textInner=sw-50;
            String shown=eventQuery;
            if(focused) shown=textDraft.substring(textVisibleStart());
            ui.clipped(shown.isEmpty()?"Search events...":shown,sx+33,sy+6,sw-72,13.5f,shown.isEmpty()?Ui.DIM:Ui.TEXT,false);
            if(focused && ((System.nanoTime()/530_000_000L)&1)==0) {
                int start=textVisibleStart();
                float caret=Math.min(sw-20,33+ui.width(textDraft.substring(start,textCursor),13.5f,false));
                g.fill(sx+caret,sy+7,1.4f,17,Ui.ACCENT);
            }
            ui.hit(sx,sy,sw-32,32,()->beginTextEdit("eventPickerSearch",eventQuery));
            if(!eventQuery.isEmpty()) {
                ui.icon("close",sx+sw-23,sy+9,14,Ui.MUTED);
                ui.hit(sx+sw-32,sy,32,32,()->{eventQuery="";eventOffset=0;beginTextEdit("eventPickerSearch","");revision++;});
            }
            int pageSize=12,maxOffset=filtered.isEmpty()?0:(filtered.size()-1)/pageSize*pageSize;
            eventOffset=Math.min(eventOffset,maxOffset);
            int end=Math.min(filtered.size(),eventOffset+pageSize);float cell=(w-40)/2;
            for(int i=eventOffset;i<end;i++) {
                String name=filtered.get(i);boolean on=EventAlerts.selected(name);
                int row=(i-eventOffset)/2,col=(i-eventOffset)%2;
                float px=x+16+col*(cell+8),py=y+87+row*29;
                float hv=ui.hover("event:"+name,px,py,cell,27);
                g.round(px,py,cell,27,6,Ui.alpha(on?Ui.ACCENT:Ui.TEXT,(on?.11f:.025f)+hv*.06f));
                g.stroke(px+7,py+6,15,15,4,1.2f,on?Ui.ACCENT:Ui.DIM);
                if(on) ui.icon("check",px+7,py+6,15,Ui.ACCENT);
                ui.clipped(name,px+30,py+5,cell-39,12.5f,Ui.TEXT,false);
                ui.hit(px,py,cell,27,act(()->UnsClient.STATS.setFlag(EventAlerts.selectionKey(name),!on)));
            }
            if(filtered.isEmpty()) ui.text("No matching events",x+18,y+100,13,Ui.MUTED,false);
            ui.text("Calendar events and Don Expresso",x+18,y+275,11.5f,Ui.DIM,false);
            ui.right((filtered.isEmpty()?0:eventOffset/pageSize+1)+" / "+(maxOffset/pageSize+1),x+w-86,y+275,12,Ui.MUTED,false);
            profitPageArrow("eventPrev",x+w-72,y+267,true,eventOffset>0,()->{eventOffset-=pageSize;revision++;});
            profitPageArrow("eventNext",x+w-42,y+267,false,eventOffset<maxOffset,()->{eventOffset+=pageSize;revision++;});
        });
    }

    private Row profitItemPicker() {
        return new Row(326,"Profit items grindable drops materials selectable search",(x,y,w,h)->{
            chrome("profitItems",x,y,w,h,false);
            Set<String> selected=selectedProfitItems();
            List<ProfitItemChoice> choices=profitItemChoices();
            int selectedChoices=(int)choices.stream().filter(item->selected.contains(item.id())).count();
            ui.text("Trackable items",x+18,y+9,15,Ui.TEXT,true);
            ui.right(selectedChoices+" selected",x+w-18,y+11,12.5f,Ui.MUTED,false);

            boolean focused=textEditing && textEditingKey.equals("profitTrackerSearch");
            String current=focused?textDraft:profitItemQuery;
            if(!current.equals(profitItemQuery)) {profitItemQuery=current;profitItemOffset=0;}
            float sx=x+18,sy=y+36,sw=w-220;
            g.round(sx,sy,sw,34,9,Ui.FIELD);
            g.stroke(sx,sy,sw,34,9,focused?1.6f:1,focused?Ui.ACCENT:Ui.BORDER);
            ui.icon("search",sx+10,sy+9,16,focused?Ui.ACCENT:Ui.MUTED);
            String placeholder="Search all sackable items...";
            if(focused) {
                textInner=sw-64;
                int start=textVisibleStart();
                String shown=textDraft.substring(start);
                if(textSelectAll && !shown.isEmpty())
                    g.round(sx+33,sy+6,Math.min(textInner,ui.width(shown,13.5f,false))+4,22,4,Ui.alpha(Ui.ACCENT,.28f));
                ui.clipped(shown.isEmpty()?placeholder:shown,sx+34,sy+9,textInner,13.5f,
                    shown.isEmpty()?Ui.DIM:Ui.TEXT,false);
                if(((System.nanoTime()/530_000_000L)&1)==0)
                    g.fill(sx+34+ui.width(textDraft.substring(start,Math.min(textCursor,textDraft.length())),13.5f,false),sy+9,1.4f,17,Ui.ACCENT);
            } else ui.clipped(current.isBlank()?placeholder:current,sx+34,sy+9,sw-50,13.5f,current.isBlank()?Ui.DIM:Ui.TEXT,false);
            ui.hit(sx,sy,sw,34,()->beginProfitSearch());
            if(!current.isEmpty()) {
                ui.icon("close",sx+sw-23,sy+10,14,Ui.MUTED);
                ui.hit(sx+sw-30,sy,30,34,()->{
                    profitItemQuery="";profitItemOffset=0;
                    if(textEditing && textEditingKey.equals("profitTrackerSearch")) {
                        textDraft="";textCursor=0;textSelectAll=false;
                    }
                    revision++;
                });
            }
            ui.button("profitSelectShown",sx+sw+10,sy,120,34,"Select matches",Ui.Kind.SECONDARY,false,()->{
                List<ProfitItemChoice> visible=filteredProfitChoices(profitItemQuery);
                boolean all=visible.stream().allMatch(item->selectedProfitItems().contains(item.id()));
                Set<String> next=selectedProfitItems();
                for(ProfitItemChoice item:visible) {
                    if(all) next.remove(item.id()); else next.add(item.id());
                }
                saveProfitItems(next);revision++;
            });
            ui.button("profitClear",x+w-70,sy,52,34,"Clear",Ui.Kind.GHOST,false,()->{
                saveProfitItems(new LinkedHashSet<>());revision++;
            });

            List<ProfitItemChoice> filtered=filteredProfitChoices(profitItemQuery);
            int pageSize=10,maxOffset=Math.max(0,((filtered.size()-1)/pageSize)*pageSize);
            profitItemOffset=Math.min(profitItemOffset,maxOffset);
            int end=Math.min(filtered.size(),profitItemOffset+pageSize);
            float top=y+80,cell=(w-44)/2;
            for(int i=profitItemOffset;i<end;i++) {
                ProfitItemChoice item=filtered.get(i);
                boolean checked=selected.contains(item.id());
                int local=i-profitItemOffset;
                float px=x+18+(local%2)*(cell+8),py=top+(local/2)*39;
                boolean hover=ui.hovered(px,py,cell,35);
                g.round(px,py,cell,35,7,Ui.alpha(checked?Ui.ACCENT:Ui.TEXT,checked?(hover?.2f:.11f):(hover?.07f:.025f)));
                g.stroke(px+9,py+7,14,14,4,1,checked?Ui.ACCENT:Ui.DIM);
                if(checked) ui.icon("check",px+9,py+7,14,Ui.ACCENT);
                ui.wrap(item.name(),px+31,py+4,cell-43,12,checked?Ui.TEXT:Ui.MUTED,13.5f,2);
                ui.hit(px,py,cell,35,act(()->toggleProfitItem(item.id())));
            }
            if(filtered.isEmpty()) ui.text("No matching items.",x+20,top+7,13,Ui.MUTED,false);
            int page=filtered.isEmpty()?0:profitItemOffset/pageSize+1;
            int pages=Math.max(1,(filtered.size()+pageSize-1)/pageSize);
            ui.text("Sack materials and sellable drops · search to narrow the list.",x+18,y+292,11.5f,Ui.DIM,false);
            ui.center(page+" / "+pages,x+w-82,y+291,12,Ui.MUTED,false);
            profitPageArrow("profitPrev",x+w-58,y+281,true,profitItemOffset>0,
                ()->{profitItemOffset=Math.max(0,profitItemOffset-pageSize);revision++;});
            profitPageArrow("profitNext",x+w-32,y+281,false,profitItemOffset<maxOffset,
                ()->{profitItemOffset=Math.min(maxOffset,profitItemOffset+pageSize);revision++;});
        });
    }

    private void profitPageArrow(String id,float x,float y,boolean left,boolean enabled,Runnable action) {
        float hover=ui.hover(id,x,y,24,24);
        int color=enabled?Ui.mix(Ui.MUTED,Ui.ACCENT,hover):Ui.DIM;
        g.round(x,y,24,24,7,Ui.mix(Ui.CARD,Ui.ACCENT,enabled?hover*.28f:.05f));
        g.stroke(x,y,24,24,7,1,Ui.alpha(enabled?Ui.BORDER_HI:Ui.BORDER,.8f));
        float midX=x+12,midY=y+12;
        float tipX=left?x+8:x+16,backX=left?x+16:x+8;
        g.line(backX,midY-5,tipX,midY,1.8f,color);
        g.line(tipX,midY,backX,midY+5,1.8f,color);
        if(enabled) ui.hit(x,y,24,24,act(action));
    }

    private List<ProfitItemChoice> filteredProfitChoices(String query) {
        String q=query.strip().toLowerCase(Locale.ROOT);
        List<ProfitItemChoice> choices=profitItemChoices();
        if(q.isEmpty()) return choices;
        return choices.stream().filter(item->item.name().toLowerCase(Locale.ROOT).contains(q)
            || item.id().toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    private List<ProfitItemChoice> profitItemChoices() {
        if(!cachedProfitItemChoices.isEmpty()) return cachedProfitItemChoices;
        List<ProfitItemChoice> choices=new ArrayList<>();
        for(String rawId:SackValues.grindableItemIds()) {
            String id=rawId.toUpperCase(Locale.ROOT).replace('-',':');
            Float npc=ItemData.INSTANCE.getNpcSellPrice(id);
            if(npc==null || npc<=0) continue;
            var stack=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
            String name=stack.isEmpty()?id.replace(':',' ').replace('_',' '):SackValues.clean(stack.getHoverName().getString());
            if(name.isBlank()) name=id.replace(':',' ').replace('_',' ');
            choices.add(new ProfitItemChoice(id,name));
        }
        choices.sort(Comparator.comparing(ProfitItemChoice::name,String.CASE_INSENSITIVE_ORDER));
        if(choices.isEmpty()) return PROFIT_ITEM_CHOICES;
        cachedProfitItemChoices=List.copyOf(choices);
        return cachedProfitItemChoices;
    }

    private Set<String> selectedProfitItems() {
        Set<String> selected=new LinkedHashSet<>();
        for(String token:UnsClient.STATS.textOption("profitTrackerItems","ENCHANTED_MITHRIL").split(",")) {
            String id=token.strip().toUpperCase(Locale.ROOT).replace('-',':');
            if(!id.isEmpty()) selected.add(id);
        }
        return selected;
    }

    private void toggleProfitItem(String id) {
        Set<String> selected=selectedProfitItems();
        if(!selected.add(id)) selected.remove(id);
        saveProfitItems(selected);
        revision++;
    }

    private void saveProfitItems(Set<String> selected) {
        UnsClient.STATS.setTextOption("profitTrackerItems",String.join(", ",selected));
        ProfitTracker.reset();
    }

    private void beginProfitSearch() {
        textEditingKey="profitTrackerSearch";textDraft=profitItemQuery;
        textEditing=true;textSelectAll=false;textCursor=textDraft.length();
        minecraft.onTextInputFocusChange(this,true);revision++;
    }

    private void editPartyRule(int index) {
        endTextEdit();
        partyEditor=index;
        if(index>=0) dTarget=72f*(index+1);
        revision++;
    }

    private void partyRows(List<Row> rows) {
        int count=PartyAssist.count();
        if(count<PartyAssist.LIMIT) {
            rows.add(actionRow("Party chat rules","First matching rule wins. Your own messages are ignored.","Add rule",true,()->{
                PartyAssist.add();
                editPartyRule(PartyAssist.count()-1);
            }));
        }
        for(int index=0;index<count;index++) {
            final int i=index;
            PartyAssist.Rule rule=PartyAssist.rule(i);
            boolean expanded=partyEditor==i;
            String key=PartyAssist.key(i);
            rows.add(new Row(64,"Party rule "+(i+1),(x,y,w,h)->{
                String id=idPrefix+key;
                chrome(id,x,y,w,h,false);
                g.round(x+14,y+14,38,36,10,Ui.alpha(Ui.ACCENT,.12f));
                ui.center(Integer.toString(i+1),x+33,y+18,17,Ui.ACCENT,true);
                ui.clipped(rule.trigger().isEmpty()?"New trigger":rule.trigger(),x+66,y+10,w-250,15,Ui.TEXT,true);
                String detail=rule.valid()?rule.command():"Set a message and a command starting with /";
                ui.clipped(detail,x+66,y+35,w-250,13,rule.valid()?Ui.MUTED:Ui.WARN,false);
                ui.button(id+"edit",x+w-166,y+15,86,34,expanded?"Close":"Edit",Ui.Kind.SECONDARY,expanded,
                    ()->editPartyRule(expanded?-1:i));
                ui.switchVisual(id,x+w-58,y+21,rule.valid() && rule.enabled());
                ui.hit(x+w-69,y+10,61,44,act(()->{
                    if(rule.valid()) PartyAssist.toggle(i);
                    else editPartyRule(i);
                }));
            }));
            if(!expanded) continue;
            rows.add(textListRow(key+"trigger","Party message","Full message, any case.",rule.trigger(),"Example: !warp"));
            rows.add(textListRow(key+"command","Your command","Include the slash.",rule.command(),"Example: /p warp"));
            rows.add(new Row(56,"Rule order",(x,y,w,h)->{
                chrome(key+"order",x,y,w,h,false);
                ui.text("Rule "+(i+1)+" of "+count,x+18,y+17,14,Ui.MUTED,true);
                if(i>0) ui.button(key+"up",x+w-350,y+11,102,34,"Move up",Ui.Kind.SECONDARY,false,
                    act(()->{PartyAssist.move(i,i-1);editPartyRule(i-1);}));
                if(i+1<count) ui.button(key+"down",x+w-240,y+11,112,34,"Move down",Ui.Kind.SECONDARY,false,
                    act(()->{PartyAssist.move(i,i+1);editPartyRule(i+1);}));
                ui.button(key+"remove",x+w-120,y+11,104,34,"Remove",Ui.Kind.GHOST,false,
                    act(()->{PartyAssist.remove(i);editPartyRule(-1);}));
            }));
        }
        rows.add(noteRow("One-second delay","Party > Alex: !warp   runs   /p warp   with the example rule.",
            "Works with any rank or no rank. Only the saved command runs."));
    }

    private boolean quickFishStyleExpanded;
    private Row quickFishStyleDropdown() {
        String[] styles={"HUD with Borders","HUD without Borders","Chat Only"};
        return new Row(quickFishStyleExpanded?178:62,"HUD Style",(x,y,w,h)->{
            chrome("quickFishStyle",x,y,w,h,false);
            ui.text("HUD Style",x+18,y+20,15,Ui.TEXT,true);
            int selected=QuickFish.hudStyle();
            float bx=x+w-270;
            ui.button("quickFishStyleOpen",bx,y+13,252,36,styles[selected]+"  v",Ui.Kind.SECONDARY,quickFishStyleExpanded,
                ()->{quickFishStyleExpanded=!quickFishStyleExpanded;revision++;});
            if(quickFishStyleExpanded) for(int i=0;i<styles.length;i++) {
                final int choice=i;
                ui.button("quickFishStyle"+i,bx,y+56+i*37,252,34,styles[i],Ui.Kind.SECONDARY,selected==i,act(()->{
                    UnsClient.STATS.setOption("quickFishHudStyle",choice);
                    quickFishStyleExpanded=false;revision++;
                }));
            }
        });
    }
    private Row farmerLaneRow(int lane) {
        int keys=ProgrammableFarmer.keys(lane);
        boolean valid=FarmRoute.hasDirection(keys);
        return new Row(64,"Lane "+lane,(x,y,w,h)->{
            String id=idPrefix+"farmerLane"+lane;
            chrome(id,x,y,w,h,false);
            ui.text("Lane "+lane,x+18,y+12,15,Ui.TEXT,true);
            ui.clipped(valid?"Select all keys to hold together.":"Choose keys that move you.",
                x+18,y+36,w-300,12.5f,valid?Ui.MUTED:Ui.WARN,false);
            for(int i=0;i<4;i++) {
                int bit=1<<i;
                boolean selected=(keys&bit)!=0;
                ui.button(id+i,x+w-250+i*60,y+14,52,36,String.valueOf("WASD".charAt(i)),
                    selected?Ui.Kind.PRIMARY:Ui.Kind.SECONDARY,selected,act(()->ProgrammableFarmer.toggleKey(lane,bit)));
            }
        });
    }
    private Row moduleKeyRow(KeyMapping mapping,String label,String detail) {
        boolean listening=moduleBinding==mapping;
        String key=listening?"Press a key or mouse button":mapping.isUnbound()
            ?"Not bound":mapping.getTranslatedKeyMessage().getString();
        return keyRow(label,detail,key,listening,
            ()->{moduleBinding=mapping;revision++;},()->setModuleKey(mapping,InputConstants.UNKNOWN));
    }
    private void redSandRows(List<Row> rows) {
        rows.add(moduleKeyRow(UnsClient.redSandKey,"Start / stop","Start within 4 blocks of the route."));
        rows.add(toggleRow("Drill ability","Use a drill from your hotbar when ready.",RedSandFarmer.drill(),
            ()->UnsClient.STATS.setFlag("redSandDrill",!RedSandFarmer.drill())));
        rows.add(toggleRow("Filet O' Fortune","Use a filet from your hotbar once per hour.",RedSandFarmer.filet(),
            ()->UnsClient.STATS.setFlag("redSandFilet",!RedSandFarmer.filet())));
        var route=RedSandFarmer.route;
        rows.add(new Row(64,"Route",(x,y,w,h)->{
            String id=idPrefix+"sandRoute";
            chrome(id,x,y,w,h,true);
            ui.text("Route",x+18,y+12,15,Ui.TEXT,true);
            ui.clipped(route.waypointCount()+" waypoints · config/rsm_route.txt",x+18,y+36,w-160,12.5f,Ui.MUTED,false);
            Runnable expand=()->{routeExpanded=!routeExpanded;revision++;};
            ui.hit(x,y,w,h,expand);
            ui.button(id+"expand",x+w-122,y+15,104,34,routeExpanded?"Collapse":"Expand",Ui.Kind.SECONDARY,routeExpanded,expand);
        }));
        if(!routeExpanded) return;
        if(route.error()!=null) {
            rows.add(actionRow("Route unavailable",route.error(),"Reload",false,route::load));
            return;
        }
        rows.add(actionRow("Add waypoint","Stand at the next point. A loop needs at least 4 points.","Add here",true,()->{
            var p=minecraft.player;
            if(p!=null) route.add(p.getX(),p.getZ(),p.getY());
        }));
        for(int i=0;i<route.waypointCount();i++) {
            int index=i;
            var p=route.point(i);
            String coords=Double.isNaN(p.y())?String.format(Locale.ROOT,"X %.2f   Z %.2f",p.x(),p.z())
                :String.format(Locale.ROOT,"X %.2f   Y %.2f   Z %.2f",p.x(),p.y(),p.z());
            rows.add(new Row(48,"Waypoint "+(i+1),(x,y,w,h)->{
                String id=idPrefix+"sandPoint"+index;
                chrome(id,x,y,w,h,false);
                ui.text("#"+(index+1),x+18,y+14,14,Ui.TEXT,true);
                ui.clipped(coords,x+70,y+15,w-200,13,Ui.MUTED,false);
                ui.button(id+"remove",x+w-122,y+9,104,30,"Remove",Ui.Kind.SECONDARY,false,act(()->route.remove(index)));
            }));
        }
    }
    private void farmerRows(List<Row> rows) {
        rows.add(moduleKeyRow(UnsClient.farmerKey,"Start / pause","Press again to resume the saved lane."));
        rows.add(farmerLaneRow(1));
        rows.add(farmerLaneRow(2));
        rows.add(choicesRow("Resume on","Saved automatically after each turn.",new String[]{"Lane 1","Lane 2"},
            ProgrammableFarmer.savedLane()-1,choice->ProgrammableFarmer.setLane(choice+1)));
        var end=ProgrammableFarmer.farmEnd();
        rows.add(actionRow("Farm end",end==null?"Stand on the last block of your farm.":"Saved block · "+end.toShortString(),
            "Set here",true,()->ProgrammableFarmer.markEnd(minecraft)));
        rows.add(noteRow("Timing and pauses","Starts, turns and warps take 0.5–1.5 s. Menus pause the farmer.",
            "Farm end resets to lane 1. Press your key to resume after /warp garden."));
    }
    private Row dianaToggle(String key,boolean fallback,String label,String detail) {
        boolean value=Diana.flag(key,fallback);
        return toggleRow(label,detail,value,()->UnsClient.STATS.setFlag("diana."+key,!value));
    }
    private Row dianaSlider(String key,String label,String detail,int initial,int min,int max) {
        return stepSlider("diana."+key,label,detail,initial-min,max-min+1,i->String.format(Locale.ROOT,"%,d",i+min));
    }
    private Row dianaChoice(String key,String label,String detail,int initial,String... choices) {
        return choicesRow(label,detail,choices,Diana.option(key,initial,choices.length),i->UnsClient.STATS.setOption("diana."+key,i));
    }
    private Row dianaEditor() {
        return actionRow("Position and size","Move and resize the Diana trackers.","Open HUD editor",false,this::openHudEditor);
    }
    private boolean soundList;
    private int soundOffset;
    private long confirmTrackerReset;
    private String resetKind="";
    private void dianaRows(List<Row> rows) {
        switch(dialogPage) {
            case 0 -> {
                rows.add(noteRow("Mythological Ritual","Keep a Diana spade in your hotbar in the Hub.","Ancestral, Archaic and Deific Spades are supported."));
                rows.add(dianaToggle("highlight",true,"Highlight Rare Diana Mobs","Highlight Sphinx, Minos Inquisitor, Manticore and King Minos."));
                rows.add(colorRow("Rare Diana Mob Highlight","diana.highlightColor",4));
                rows.add(dianaToggle("pet",true,"Griffin Pet Warning","Warn when you hold a spade without a Griffin equipped."));
                rows.add(dianaToggle("mute",true,"Mute Bugged Spade Sounds","Suppress the stray low-pitched music from the spade."));
                rows.add(dianaEditor());
            }
            case 1 -> {
                rows.add(dianaToggle("guess",false,"Guess Next Burrow","Use the spade particle trail to predict the next location."));
                rows.add(dianaSlider("beacon","Beacon Distance","Minimum distance in blocks. Set to -1 to disable beacons.",10,-1,400));
                rows.add(stepSlider("diana.scale","Text Scale","Waypoint label size.",90,241,i->(i+10)+"%"));
                rows.add(dianaToggle("multi",true,"Multi Guesses","Keep previous guesses when aiming at a new location."));
                rows.add(dianaToggle("nearby",false,"Nearby Detection","Identify Start, Mob and Treasure burrows from nearby particles."));
                rows.add(dianaToggle("line",true,"Line To Next","Draw a line to the nearest burrow or shared mob."));
                rows.add(dianaToggle("arrow",true,"Guess From Arrow","Use the arrow at a freshly dug burrow."));
                rows.add(dianaToggle("warnFail",true,"Warn On Failure","Show Use Spade if the arrow has no valid target."));
                rows.add(dianaToggle("warnChain",true,"Warn On Chain Complete","Show Use Spade if no burrow is within 90 blocks."));
                rows.add(dianaToggle("sub",false,"Render SubGuesses","Link equally likely blocks in grey."));
                rows.add(dianaToggle("clear",false,"Clear On World Change","Discard old guesses when changing worlds."));
                for(var k:DianaBurrows.Kind.values()) rows.add(colorRow(k.label+" Color","diana."+k.key,k.tint));
                rows.add(dianaChoice("block","Waypoints Filled","Burrow marker style.",0,"Full Block","Block Outline"));
                rows.add(dianaSlider("outline","Outline Width","Line width when using Block Outline.",1,1,10));
            }
            case 2 -> {
                rows.add(dianaToggle("warp",false,"Nearest Warp","Show a faster Hub warp in the center of the screen."));
                rows.add(moduleKeyRow(UnsClient.dianaWarpKey,"Warp Key","Press to use the suggested warp."));
                rows.add(dianaSlider("difference","Warp Distance","Minimum number of blocks saved by warping.",10,0,200));
                rows.add(noteRow("Ignored Warps","Enabled entries are skipped when selecting a warp.","Taylor is ignored by default."));
                for(var warp:DianaRules.WARPS) rows.add(dianaToggle("ignore."+warp.command(),warp.command().equals("taylor"),
                    warp.name(),"/warp "+warp.command()));
            }
            case 3 -> {
                rows.add(dianaToggle("sharing",false,"Rare Diana Mob Waypoint Sharing","Share coordinates in party chat and show party waypoints."));
                rows.add(dianaToggle("focus",false,"Focus","Hide burrow markers while party waypoints are active."));
                rows.add(dianaToggle("instant",true,"Instant Share","Automatically post your rare mob coordinates in party chat."));
                rows.add(moduleKeyRow(UnsClient.dianaShareKey,"Share Key","Manually share your most recent living rare mob."));
                rows.add(dianaToggle("despawn",true,"Show Despawn Time","Count down from 75 seconds on shared markers."));
                rows.add(dianaToggle("global",false,"Read Global Chat","Also accept rare mob coordinates from public chat."));
                for(String mob:DianaRules.RARE) rows.add(dianaToggle("share."+mob,true,"Share "+mob,"Allow sending this mob's location."));
                for(String mob:DianaRules.RARE) rows.add(dianaToggle("receive."+mob,true,"Receive "+mob,"Show this mob's shared waypoints."));
                rows.add(textListRow("diana.sound","Notification Sound","Minecraft sound ID.",Diana.DEFAULT_SOUND,"Example  entity.experience_orb.pickup"));
                rows.add(stepSlider("diana.pitch","Pitch","Rare mob notification sound.",5,16,i->String.format(Locale.ROOT,"%.1f",.5f+i*.1f)));
                rows.add(actionRow("Test Sound","Preview the selected notification.","Play",false,Diana::playSound));
                rows.add(actionRow("List of Sounds","Browse sounds available in this client.",soundList?"Close list":"Browse",false,()->{
                    soundList=!soundList;soundOffset=0;
                }));
                if(soundList) soundPicker(rows);
                rows.add(actionRow("Clear shared waypoints","Remove current party markers.","Clear",false,Diana::clearShared));
            }
            case 4,5 -> {
                boolean items=dialogPage==4;
                String kind=items?"profit":"mobs";
                rows.add(dianaToggle(kind,false,items?"Diana Profit Tracker":"Mythological Creature Tracker",
                    items?"Track drops, dug coins and profit per burrow.":"Count creatures dug up during the ritual."));
                if(!items) {
                    rows.add(dianaToggle("percent",false,"Show Percentage","Show how frequently each creature spawned."));
                    rows.add(dianaToggle("hideChat",false,"Hide Chat","Hide creature dig messages after counting them."));
                    rows.add(dianaToggle("blackHole",false,"Black Hole Title","Warn for Cretan Bull, Harpy and Minotaur."));
                }
                rows.add(dianaEditor());
                rows.add(dianaToggle(kind+".universal",false,"Use Universal Settings","Use the common settings from the Trackers tab."));
                rows.add(actionRow("Sync Settings","Copy the universal values into this tracker.","Copy settings",false,()->UnsClient.STATS.syncDianaTracker(kind)));
                rows.add(actionRow("Universal Settings","Configure the shared defaults for both trackers.","Trackers",false,()->{
                    endTextEdit();dialogPage=6;dScroll=dTarget=0;
                }));
                if(!Diana.flag(kind+".universal",false)) trackerRows(rows,kind+".",items);
                String prefix=DianaTracker.settings(kind);
                if(Diana.option(prefix+"mode",2,3)==2)
                    rows.add(dianaToggle(kind+".session",true,"Show This Session","Turn off to show totals for this profile."));
                if(Diana.flag(prefix+"search",false))
                    rows.add(textListRow("diana."+kind+".query","Tracker Search","Filter visible entries.","",items?"Example  Feather":"Example  Minos"));
                rows.add(actionRow("Reset tracker","Clear session and profile totals for this tracker.",confirmTrackerReset>System.currentTimeMillis() && kind.equals(resetKind)?"Confirm reset":"Reset",false,()->{
                    long now=System.currentTimeMillis();
                    if(confirmTrackerReset>now && kind.equals(resetKind)) {DianaTracker.clear(kind);confirmTrackerReset=0;}
                    else {confirmTrackerReset=now+4000;resetKind=kind;}
                }));
            }
            case 6 -> {
                rows.add(noteRow("Universal Settings","Shared defaults for both Diana trackers.","Enable Use Universal Settings in Profit or Creatures to follow changes."));
                trackerRows(rows,"universal.",true);
            }
        }
    }
    private void trackerRows(List<Row> rows,String p,boolean items) {
        rows.add(dianaChoice(p+"mode","Default Display Mode","Which counts to show.",2,"Total","This Session","Remember Last"));
        rows.add(dianaToggle(p+"uptime",true,"Show Uptime","Show active tracking time."));
        rows.add(dianaToggle(p+"onlySession",true,"Only Show Session Uptime","Hide uptime in Total mode."));
        rows.add(stepSlider("diana."+p+"afk","AFK Timeout","Pause the timer after inactivity.",3,60,i->(15*(1+i))+" s"));
        rows.add(dianaToggle(p+"search",false,"Tracker Search","Enable the search field in this tracker's settings."));
        if(!items) return;
        rows.add(dianaChoice(p+"source","Change Price Source","Value tracked drops.",0,"BZ Instant Buy","BZ Instant Sell","NPC Sell"));
        rows.add(dianaToggle(p+"recent",true,"Recent Drops","Highlight new drops in green."));
        rows.add(dianaToggle(p+"exclude",false,"Exclude Hidden","Only include visible items in the profit total."));
        rows.add(dianaToggle(p+"table",true,"Show as Table","Align item columns."));
        rows.add(dianaSlider(p+"limit","Items Shown","Maximum number of item lines.",10,3,30));
        rows.add(dianaToggle(p+"hourly",true,"Show Profit Per Hour","Use active tracking time to estimate hourly profit."));
        rows.add(dianaToggle(p+"hideValue",true,"Hide with Item Value","Hide profit when the sack value panel is visible."));
        rows.add(dianaToggle(p+"inventory",false,"Hide outside Inventory","Only show profit in inventory screens."));
        rows.add(dianaToggle(p+"chat",true,"Price in Chat","Print the value of expensive drops."));
        rows.add(dianaSlider(p+"minChat","Minimum Price","Minimum value for chat in coins.",5000000,1,20000000));
        rows.add(dianaToggle(p+"title",true,"Title Warning","Show expensive drops as a title."));
        rows.add(dianaSlider(p+"minTitle","Title Price","Minimum value for a title in coins.",5000000,1,50000000));
        rows.add(textListRow("diana."+p+"order","Text Order","Columns in order.","amount,name,price","Available  icon, amount, name, price"));
    }
    private void soundPicker(List<Row> rows) {
        rows.add(textListRow("diana.soundFilter","Filter sounds","Search by name.","","Example  pling"));
        String query=UnsClient.STATS.textOption("diana.soundFilter","").toLowerCase(Locale.ROOT);
        var sounds=net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet().stream()
            .map(Object::toString).filter(id->id.contains(query)).sorted().toList();
        int pages=Math.max(1,(sounds.size()+7)/8);
        soundOffset=Math.min(soundOffset,pages-1);
        rows.add(stepperRow("Sounds",sounds.size()+" results",(soundOffset+1)+" / "+pages,
            ()->soundOffset=Math.max(0,soundOffset-1),()->soundOffset=Math.min(pages-1,soundOffset+1),null));
        for(String id:sounds.stream().skip(soundOffset*8L).limit(8).toList())
            rows.add(actionRow(id,"Set as notification sound.","Select",false,()->UnsClient.STATS.setTextOption("diana.sound",id)));
    }
    private static final Set<Integer> HUD_DESIGN_MODULES=Set.of(4,5,6,7,8,13,16,20,21,22,23,25,27,32,33,36,37,39,42,43,47,48,50,64,72,83,94,95,96,97,104);
    private List<Row> dialogRows(int index) {
        List<Row> rows=new ArrayList<>();
        if(HUD_DESIGN_MODULES.contains(index) && (index!=64 || dialogPage==0))
            rows.add(choicesRow(index==37?"Terminal style":"HUD design","Follow default uses the global HUD design.",
                new String[]{"Follow default","Minecraft Light","Minecraft Dark","Clear Glass"},
                HudStyle.choiceFor(index),i->HudStyle.setChoice(index,i)));
        if(DungeonTools.isModule(index)) {
            dungeonRows(rows,index);
            return rows;
        }
        switch(index) {
            case 87 -> etherwarpRows(rows);
            case 88 -> rows.add(noteRow("Manual disconnect confirmation","Adds a confirmation to the pause menu's Disconnect button.","Connection errors and server kicks continue to use Minecraft's normal handling."));
            case 89 -> shortcutRows(rows);
            case 90 -> {
                rows.add(moduleKeyRow(UnsClient.mouseLockKey,"Mouse Lock key","Press once to lock mouse-look, and again to unlock."));
                boolean garden=UnsClient.STATS.flag("mouseLockGardenOnly",true);
                rows.add(toggleRow("Garden only","Larp Client only activates mouse lock in the Garden when this is enabled.",garden,()->UnsClient.STATS.setFlag("mouseLockGardenOnly",!garden)));
            }
            case 85,86,91 -> miningPreviewRows(rows,index);
            case 92 -> {
                rows.add(noteRow("Estimated regrowth","Only your locally chopped trees are marked. Sweep cuts are grouped into one nearby marker.","Timers are estimates (~). They disappear when logs return; observed regrowth can calibrate later estimates."));
                rows.add(stepSlider("treeRegrowthSeconds","Fallback timer","Used until this wood has an observed regrowth time.",55,596,i->(i+5)+" seconds"));
                boolean learn=UnsClient.STATS.flag("treeRegrowthLearn",true);
                rows.add(toggleRow("Learn observed regrowth times","Use observed return times separately for each island and wood type.",learn,()->UnsClient.STATS.setFlag("treeRegrowthLearn",!learn)));
                rows.add(colorRow("Marker color","treeRegrowthColor",5));
                rows.add(stepSlider("treeRegrowthRange","Display range","Only render nearby tree timers.",48,113,i->(i+16)+"m"));
                rows.add(actionRow("Active markers","Clear current markers.","Clear",false,TreeRegrowth::reset));
            }
            case 93 -> equipmentPresetRows(rows);
            case 96 -> {
                rows.add(noteRow("Recorded rare drops","Logs server rare-drop messages even when on-screen drop alerts are disabled.","History is saved separately for each SkyBlock profile. Prices are captured when the item drops; unknown prices stay unknown."));
                rows.add(choicesRow("Recorded price","Choose how new log entries are valued.",new String[]{"NPC sell","Bazaar instant sell"},UnsClient.STATS.option("rareDropLogPrice",0,2),i->UnsClient.STATS.setOption("rareDropLogPrice",i)));
                rows.add(actionRow("Collection log","Browse saved drops and search by item name. Also available with /uns drops.","Open log",true,()->net.minecraft.client.Minecraft.getInstance().gui.setScreen(new RareDropLogScreen(this))));
            }
            case 97 -> {
                rows.add(noteRow("Slayer session","Boss kills and fight times are tracked independently of Slayer Assist.","Tracks base Slayer materials plus reported rare drops. Quest costs use observed purse payments and auto-slayer bank messages; unobserved payments are marked."));
                rows.add(choicesRow("Drop value","Price new Slayer drops using the selected source.",new String[]{"NPC sell","Bazaar instant sell"},UnsClient.STATS.option("slayerSessionPrice",0,2),i->UnsClient.STATS.setOption("slayerSessionPrice",i)));
                boolean background=UnsClient.STATS.flag("slayerSessionBackground",true);
                rows.add(toggleRow("HUD background","Show the current HUD design behind session statistics.",background,()->UnsClient.STATS.setFlag("slayerSessionBackground",!background)));
                rows.add(actionRow("Position and size","Move or resize the Slayer session HUD.","HUD editor",false,this::openHudEditor));
                rows.add(actionRow("Current session","Clear this session's kills, times, costs and drop value.","Reset session",false,SlayerSessionSummary::reset));
            }
            case 98 -> {
                rows.add(noteRow("Hotspot overlay","Highlights confirmed fishing hotspots using their ring particle colors.","A hotspot's label establishes its center; several matching ring particles establish its radius. It clears when the hotspot despawns or the world changes."));
                boolean fill=UnsClient.STATS.flag("fishingHotspotFill",true),outline=UnsClient.STATS.flag("fishingHotspotOutline",true);
                rows.add(toggleRow("Fill hotspot circle","Add a transparent surface inside the observed particle ring.",fill,()->UnsClient.STATS.setFlag("fishingHotspotFill",!fill)));
                rows.add(toggleRow("Outline circle","Draw the edge in the same observed particle color.",outline,()->UnsClient.STATS.setFlag("fishingHotspotOutline",!outline)));
                rows.add(stepSlider("fishingHotspotOpacity","Fill opacity","Transparency of the hotspot surface. Default: 80%.",FishingHotspots.DEFAULT_OPACITY,76,i->(i+5)+"%"));
                rows.add(actionRow("Detected hotspots","Clear cached centers and radius observations.","Reset",false,FishingHotspots::clear));
            }
            case 99 -> rows.add(stepSlider("tooltipScrollStep","Scroll speed","Wheel down moves an oversized tooltip up; wheel up moves it back. Hovering a different item resets its position.",12,49,i->(i+12)+" pixels"));
            case 100 -> {
                rows.add(noteRow("Rescue Mission","Open the Rescue quest at the Quest Board to read its tier, then talk to the recruiter and Undercover Agent.","Mage A-D and Barbarian A-D/S variants are included. Mage S-rank has no route data."));
                boolean agent=UnsClient.STATS.flag("rescueAgentPath",true),hostage=UnsClient.STATS.flag("rescueHostagePath",true),chroma=UnsClient.STATS.flag("rescueChroma",true);
                rows.add(toggleRow("Agent path","Navigate to your faction's Undercover Agent.",agent,()->UnsClient.STATS.setFlag("rescueAgentPath",!agent)));
                rows.add(toggleRow("Hostage path","Show colored platforms and connecting lines through the rescue parkour.",hostage,()->UnsClient.STATS.setFlag("rescueHostagePath",!hostage)));
                rows.add(choicesRow("Faction","Automatic reads your current faction from the game. Select manually if it has not synced yet.",new String[]{"Automatic","Barbarian","Mage"},UnsClient.STATS.option("rescueFaction",0,3),i->UnsClient.STATS.setOption("rescueFaction",i)));
                rows.add(choicesRow("S-rank variant","Choose the Barbarian S-rank parkour route.",new String[]{"1","2"},UnsClient.STATS.option("rescueVariant",0,2),i->UnsClient.STATS.setOption("rescueVariant",i)));
                rows.add(stepSlider("rescueLookAhead","Look ahead","How many steps ahead to show. A moving platform previews the next step.",1,10,i->Integer.toString(i+1)));
                rows.add(toggleRow("Rainbow color","Animate the original rainbow platform colors on a four-second cycle.",chroma,()->UnsClient.STATS.setFlag("rescueChroma",!chroma)));
                if(!chroma) rows.add(textListRow("rescueSolidColor","Single color","Eight-digit ARGB hex; the first two digits control opacity.","3C0000FF","Example: 3C0000FF (original translucent blue)"));
                rows.add(actionRow("Parkour progress","Restart the current route after getting stuck.","Reset progress",false,RescueSolver::resetProgress));
            }
            case 101 -> {
                rows.add(noteRow("Player Profile Viewer","Use /pv [player] [page] or /uns pv [player] [page]. Running either without a name opens your own profile.","Profiles require an online Minecraft session and the profile service. Hidden API data remains unavailable."));
                rows.add(actionRow("Your profile","Open your skills, progression, inventories and profile tabs.","Open",true,PlayerProfileViewer::openSelf));
                rows.add(textListRow("profileViewerPlayer","Player name","Enter the player whose profile you want to view.","","Example: 3v4s"));
                rows.add(actionRow("Selected player","Open the player named above.","View profile",true,PlayerProfileViewer::openSaved));
            }
            case 102 -> {
                rows.add(noteRow("Enchantment highlights","Maximum-level enchants use bold, moving rainbow text. The tier immediately below uses bold gold text.","Uses the same enchant table and 2.8-second color cycle as the profile viewer. Item names, descriptions, stats and price lines are left intact."));
                boolean levels=UnsClient.STATS.flag("bookLevelNumbers",true);
                rows.add(toggleRow("Book level numbers","Show the enchant code at bottom-left and level at bottom-right, both at the same size and using the enchant's tooltip color. Stack quantities sit above; multi-enchant books use the highest level.",levels,()->UnsClient.STATS.setFlag("bookLevelNumbers",!levels)));
            }
            case 105 -> {
                rows.add(noteRow("Join automatically","After connecting to Hypixel, join SkyBlock once the main lobby has synced.","Runs once per connection. Already in SkyBlock or another game? Your current game is left alone."));
            }
            case 106 -> {
                rows.add(stepSlider("itemCollectionSeconds","Display time","How long each change stays on screen, including its fade-out.",2,6,i->(i+3)+" seconds"));
                rows.add(stepSlider("itemCollectionRows","Visible entries","Maximum number of lines in the feed.",3,8,i->Integer.toString(i+3)));
                boolean gains=UnsClient.STATS.flag("itemCollectionGains",true),losses=UnsClient.STATS.flag("itemCollectionLosses",true);
                rows.add(toggleRow("Item gains","Show positive changes in green.",gains,()->UnsClient.STATS.setFlag("itemCollectionGains",!gains)));
                rows.add(toggleRow("Item losses","Show negative changes in red.",losses,()->UnsClient.STATS.setFlag("itemCollectionLosses",!losses)));
                rows.add(noteRow("Movable text feed","Move and scale Item Collection Log in the Game HUD tab of the HUD editor.","Starts at the top right. Tracks items entering or leaving your inventory and signed sack changes. Existing holdings and rearranging inventory slots are not new gains."));
            }
            case 104 -> {
                rows.add(noteRow("Server pity counter","Enable the Pity tab widget, or open /pity and its Crimson Isle page to sync the Vanquisher counter.","750 eligible kills reach pity. Percentage-only server data is marked as an estimate; nearby players' kills are never counted as yours."));
                boolean background=UnsClient.STATS.flag("vanquisherBackground",true),bar=UnsClient.STATS.flag("vanquisherProgressBar",true),island=UnsClient.STATS.flag("vanquisherOnlyCrimson",true);
                rows.add(toggleRow("HUD background","Use your selected HUD design behind the counter.",background,()->UnsClient.STATS.setFlag("vanquisherBackground",!background)));
                rows.add(toggleRow("Progress bar","Show progress towards guaranteed pity.",bar,()->UnsClient.STATS.setFlag("vanquisherProgressBar",!bar)));
                rows.add(toggleRow("Only Crimson Isle","Hide the counter on other islands.",island,()->UnsClient.STATS.setFlag("vanquisherOnlyCrimson",!island)));
            }
            case 103 -> {
                rows.add(noteRow("Island navigation","Use /uns nav to list destinations, /uns nav <name> to search, /uns nav <x> <y> <z> for a coordinate goal, and /uns nav stop to cancel.","Relative ~ coordinates work too. Routes use bundled island maps and the same curved line renderer as Rescue Solver."));
                boolean instant=UnsClient.STATS.flag("navigationInstant",true),eye=UnsClient.STATS.flag("navigationStartEye",false),marker=UnsClient.STATS.flag("navigationMarker",true),distance=UnsClient.STATS.flag("navigationDistance",true);
                rows.add(toggleRow("Instant navigation","Start immediately for an exact destination name or a single search result.",instant,()->UnsClient.STATS.setFlag("navigationInstant",!instant)));
                rows.add(toggleRow("Start from eye","Start the curved line at eye height instead of the Rescue Solver's lower anchor.",eye,()->UnsClient.STATS.setFlag("navigationStartEye",!eye)));
                rows.add(toggleRow("Destination box","Highlight the destination through blocks.",marker,()->UnsClient.STATS.setFlag("navigationMarker",!marker)));
                rows.add(toggleRow("Distance and progress","Show route distance and completion percentage on the destination label.",distance,()->UnsClient.STATS.setFlag("navigationDistance",!distance)));
                rows.add(colorRow("Route color","navigationColor",7));
                rows.add(actionRow("Current destination",Navigation.destination(),"Stop navigation",false,()->Navigation.stop(true)));
            }
            case 95 -> {
                rows.add(noteRow("Coordinate messages","Player and server chat coordinate messages get an UNS Display waypoint [SHOW WAYPOINT] button.","Recognizes X: 123, Y: 64, Z: -456 or 123, 64, -456 or 123 64 -456. Clicking starts a 60-second marker; no server command is sent."));
                rows.add(noteRow("Remove a waypoint","Open chat to use the cursor, then Shift-left-click a waypoint label. You can also aim at its label and Shift-left-click in-game.","Use /cwaypoint clear to remove all active markers. Changing worlds or disabling the module also clears them."));
                boolean line=UnsClient.STATS.flag("chatWaypointLine",true);
                rows.add(toggleRow("Waypoint line","Draw a guide line to each active chat waypoint using the Navigation and Rescue Solver line style. Turning it off keeps the waypoint marker.",line,()->UnsClient.STATS.setFlag("chatWaypointLine",!line)));
                rows.add(colorRow("Waypoint color","chatWaypointColor",4));
                rows.add(actionRow("Active chat waypoints","Remove all current chat markers.","Clear waypoints",false,()->ChatWaypoints.clear(true)));
            }
            case 94 -> {
                rows.add(noteRow("Session gains only","Counts one combined inventory + sack balance, including compacting wood. Existing stock is the baseline.","Storage menus and island syncs are rebased. XP comes from the server's foraging XP updates."));
                rows.add(choicesRow("Sell price","Price mode changes value calculations without resetting your wood gains.",new String[]{"NPC sell","Bazaar instant sell"},UnsClient.STATS.option("foragingTrackerPrice",0,2),i->UnsClient.STATS.setOption("foragingTrackerPrice",i)));
                boolean background=UnsClient.STATS.flag("foragingTrackerBackground",true);
                rows.add(toggleRow("HUD background","Use the selected HUD design behind the tracker.",background,()->UnsClient.STATS.setFlag("foragingTrackerBackground",!background)));
                boolean only=UnsClient.STATS.flag("foragingTrackerOnlyIslands",true);
                rows.add(toggleRow("Only show in foraging locations","Hide the HUD away from foraging islands, the Hub and your private island.",only,()->UnsClient.STATS.setFlag("foragingTrackerOnlyIslands",!only)));
                rows.add(actionRow("Position and size","Move and resize the Foraging Session Tracker.","HUD editor",false,this::openHudEditor));
                rows.add(actionRow("Session","Start a new session without counting existing inventory or sacks.","Reset session",false,ForagingTracker::reset));
            }
            case 84 -> {
                rows.add(noteRow("Item prices","Prices are for one item. Hold Shift to see the whole stack's value.","Only available synced prices are shown. NPC prices start on; Bazaar lines start off for Ironman."));
                for(String[] line:new String[][]{{"itemPriceBazaarBuy","Bazaar buy","Show the instant-buy price for one item."},{"itemPriceBazaarSell","Bazaar sell","Show the instant-sell price for one item."},{"itemPriceNpcSell","NPC sell","Show how much an NPC pays for one item."}}) {
                    boolean value=UnsClient.STATS.flag(line[0],line[0].equals("itemPriceNpcSell"));
                    rows.add(toggleRow(line[1],line[2],value,()->UnsClient.STATS.setFlag(line[0],!value)));
                }
                boolean museum=UnsClient.STATS.flag("itemInfoMuseum",true);
                rows.add(toggleRow("Museum donation status","Show whether an eligible item is donated on this profile. Open the Museum to sync its data.",museum,
                    ()->UnsClient.STATS.setFlag("itemInfoMuseum",!museum)));
            }
            case 83 -> kuudraRows(rows);
            case 65 -> {
                rows.add(moduleKeyRow(UnsClient.slotSwapKey,"Pair / unpair slots","Press over two slots to link them. Press again on either to unlink."));
                rows.add(noteRow("Shift-click to swap","Hover a linked slot to see both ends of the pair.",
                    "Only your inventory, hotbar and armor slots can be linked."));
            }
            case 64 -> dianaRows(rows);
            case 61 -> farmerRows(rows);
            case 62 -> redSandRows(rows);
            case 58 -> rows.add(gameFontRow());
            case 57 -> {
                rows.add(gameFontRow());
                int size = UnsClient.STATS.option("customChatSize", 100, 151);
                rows.add(sliderRow("Size","Scale the chat, input and suggestions.",size+"%",(size-60)/90f,
                    value->{UnsClient.STATS.setOption("customChatSize",60+Math.round(value*90));CustomChat.refresh();}));
                int fade = CustomChat.fade(), history = CustomChat.history(), opacity = CustomChat.opacity();
                rows.add(sliderRow("Fade Time","Seconds to show chat after a message arrives.",fade+" s",(fade-1)/59f,
                    value->UnsClient.STATS.setOption("customChatFade",1+Math.round(value*59))));
                rows.add(sliderRow("Visible History","Maximum lines while open or peeking.",Integer.toString(history),(history-5)/55f,
                    value->UnsClient.STATS.setOption("customChatHistory",5+Math.round(value*55))));
                rows.add(sliderRow("Background Opacity","Opacity of the chat panel and input background.",opacity+"%",opacity/100f,
                    value->UnsClient.STATS.setOption("customChatOpacity",Math.round(value*100))));
                boolean compact=UnsClient.STATS.flag("customChatCompact",false);
                rows.add(toggleRow("Compact Chat","Group adjacent identical unsigned messages received within a minute.",compact,
                    ()->{UnsClient.STATS.setFlag("customChatCompact",!compact);CustomChat.refresh();}));
                rows.add(noteRow("Chat Peek","Hold the Chat Peek key to reveal older messages.",
                    "Set the key in Minecraft Options → Controls → Key Binds → Uns."));
            }
            case 56 -> {
                rows.add(choicesRow("Item icon size","Choose how large items appear in the custom hotbar.",
                    new String[]{"Normal","Larger"},UnsClient.STATS.option("customHotbarIconSize",0,2),
                    choice->UnsClient.STATS.setOption("customHotbarIconSize",choice)));
                rows.add(gameFontRow());
                rows.add(colorRow("Selected slot color","customHotbarColor",3));
                boolean animate=UnsClient.STATS.flag("customHotbarAnimation",true);
                rows.add(toggleRow("Smooth selection","Slide the outline smoothly when changing slots.",animate,
                    ()->UnsClient.STATS.setFlag("customHotbarAnimation",!animate)));
                boolean nameBackground=UnsClient.STATS.flag("customHotbarItemNameBackground",true);
                rows.add(toggleRow("Item name background","Show the background and border behind the selected item's name.",nameBackground,
                    ()->UnsClient.STATS.setFlag("customHotbarItemNameBackground",!nameBackground)));
                int opacity=CustomHotbar.backgroundOpacity();
                rows.add(sliderRow("Background opacity","Adjust the hotbar and item-name background opacity together.",opacity+"%",(opacity-20)/80f,
                    value->UnsClient.STATS.setOption("customHotbarOpacity",20+Math.round(value*80))));
            }
            case 55 -> {
                for(var setting:Viewmodel.TOGGLES) {
                    boolean on=setting.value();rows.add(toggleRow(setting.title(),setting.detail(),on,()->UnsClient.STATS.setFlag("viewmodel."+setting.key(),!on)));
                }
                for(var setting:Viewmodel.VALUES)
                    rows.add(stepSlider("viewmodel."+setting.key(),setting.title(),setting.detail(),setting.initialIndex(),setting.steps(),setting::label));
                rows.add(actionRow("Reset Viewmodel","Restore neutral transforms and the default swing/equip settings.","Reset",false,Viewmodel::resetSettings));
            }
            case 53 -> {
                String key = zoomBinding ? "Press a key or mouse button" : UnsClient.zoomKey.isUnbound()
                    ? "Not bound" : UnsClient.zoomKey.getTranslatedKeyMessage().getString();
                rows.add(keyRow("Zoom key","Hold to zoom. Scroll to change magnification.",key,zoomBinding,
                    ()->{zoomBinding=true;revision++;},()->setZoomKey(InputConstants.UNKNOWN)));
                boolean animation=UnsClient.STATS.flag("zoomAnimation",true);
                rows.add(toggleRow("Smooth zoom","Animate zooming in, scrolling and returning to normal view.",animation,
                    ()->UnsClient.STATS.setFlag("zoomAnimation",!animation)));
                int duration=UnsClient.STATS.option("zoomAnimationDuration",300,601);
                rows.add(sliderRow("Transition duration","Higher values make the zoom transition slower.",duration+" ms",(duration-100)/500f,
                    value->UnsClient.STATS.setOption("zoomAnimationDuration",100+Math.round(value*20)*25)));
                int factor=UnsClient.STATS.option("zoomDefaultFactor",4,11);
                rows.add(sliderRow("Starting zoom","Magnification when you first hold the Zoom key.",factor+"x",(factor-2)/8f,
                    value->UnsClient.STATS.setOption("zoomDefaultFactor",2+Math.round(value*8))));
            }
            case 52 -> {
                rows.add(playerGlowAddRow());
                rows.add(playerGlowList());
                rows.add(noteRow("Player entities only","Uses Minecraft's glowing outline through walls; named mobs and armor stands are ignored.",
                    "Commands: /uns glow add <name> and /uns glow remove <name>."));
            }
            case 50 -> {
                boolean background=UnsClient.STATS.flag("forgeTimerBackground",true);
                rows.add(toggleRow("Background","Show the selected HUD panel design.",background,
                    ()->UnsClient.STATS.setFlag("forgeTimerBackground",!background)));
                boolean ready=UnsClient.STATS.flag("forgeTimerShowReady",true);
                rows.add(toggleRow("Show completed items","Keep ready items visible until claimed.",ready,
                    ()->UnsClient.STATS.setFlag("forgeTimerShowReady",!ready)));
                rows.add(noteRow("Sync and commands","Open the Forge once to sync your slots. Move and resize this panel in the HUD editor.",
                    "Use /uns forge or /larp forge; hover each chat item for its local completion time."));
            }
            case 49 -> {
                int volume=UnsClient.STATS.option("secretStuffVolume",100,501);
                rows.add(sliderRow("Volume","Volume of the Secret Stuff audio, from 0% to 500%.",volume+"%",volume/500f,
                    t->UnsClient.STATS.setOption("secretStuffVolume",Math.round(t*500))));
                rows.add(toggleRow("Secret thing 2","It's a secret V2 :>",LtrClient.optedIn(),()->LtrClient.consent(this)));
            }
            case 48 -> {
                rows.add(choicesRow("Checklist layout","Show progress bars or fit more ingredients in a compact list.",
                    new String[]{"Minecraft cards","Compact checklist"},UnsClient.STATS.option("craftHelperLayout",0,2),
                    i->UnsClient.STATS.setOption("craftHelperLayout",i)));
                rows.add(textListRow("craftHelperItem","Target item","Hypixel name or item ID.","","Example: Titanium Drill DR-X455"));
                rows.add(textListRow("craftHelperAmount","Quantity","Number of crafts to track.","1","Example: 1, 16, or 64 (without commas)"));
                rows.add(actionRow("Choose recipe","Open an item recipe and click Track.","Open recipes",true,
                    ()->minecraft.gui.setScreen(new ItemSearchScreen(this))));
                rows.add(actionRow("Position and size","Move the panel in the Inventory HUD tab.","Open HUD editor",false,this::openHudEditor));
                rows.add(noteRow("Ingredient checklist","Red: none. Orange: some. Green: enough.","Counts all synced storage. Scroll the panel for more ingredients."));
            }
            case 43 -> {
                rows.add(noteRow("Starts on your first cast","Enable Quick Fish, then cast your rod to start a session.",
                    "Disabled inside Kuudra, including pending recasts. Crimson Isle fishing is supported. Stops on world changes or after five minutes idle."));
                rows.add(noteRow("Single-cast protection","One confirmed fishing ding can reel once and recast once. Fresh hooks must settle in water or lava before bite detection arms.","Held right-click is treated as a tap while using a rod. If a hook update times out, automation pauses until you cast manually; it never retries repeatedly."));
                int interval=UnsClient.STATS.option("quickFishInterval",0,201);
                rows.add(sliderRow("Recast interval","Wait after reeling in before casting again. Catch cooldown: 1 second.",
                    (100+interval)+" ms",interval/200f,t->UnsClient.STATS.setOption("quickFishInterval",Math.round(t*200))));
                boolean variation=UnsClient.STATS.flag("quickFishVariation",true);
                rows.add(toggleRow("Timing variation","Vary intervals by up to 10%.",variation,
                    ()->UnsClient.STATS.setFlag("quickFishVariation",!variation)));
                rows.add(quickFishStyleDropdown());
                boolean detection=UnsClient.STATS.flag("quickFishDetectionChat",true);
                rows.add(toggleRow("Fish Detected debug message","Report the fishing ding trigger in chat.",detection,
                    ()->UnsClient.STATS.setFlag("quickFishDetectionChat",!detection)));
                rows.add(actionRow("Position and size","Move or resize Quick Fish in the HUD editor.","Open HUD editor",false,this::openHudEditor));
            }
            case 46 -> {
                rows.add(choicesRow("Drill fuel display","Choose how fuel appears on the drill in your hotbar.",
                    new String[]{"Durability Bar","% as item number","Nothing"},
                    UnsClient.STATS.option("drillFuelItemDisplay",0,3),i->UnsClient.STATS.setOption("drillFuelItemDisplay",i)));
                boolean stack=UnsClient.STATS.flag("hotmStack",true);
                rows.add(toggleRow("Perk level on icon","Show the current level as a count over each HOTM perk.",stack,
                    ()->UnsClient.STATS.setFlag("hotmStack",!stack)));
                boolean progress=UnsClient.STATS.flag("hotmProgress",true);
                rows.add(toggleRow("Total powder progress","Show powder spent versus the total needed to max the perk.",progress,
                    ()->UnsClient.STATS.setFlag("hotmProgress",!progress)));
                boolean shift=UnsClient.STATS.flag("hotmShiftCost",true);
                rows.add(toggleRow("Shift upgrade cost","Show the powder cost to upgrade up to 10 levels.",shift,
                    ()->UnsClient.STATS.setFlag("hotmShiftCost",!shift)));
                boolean total=UnsClient.STATS.flag("hotmTotalLeft",true);
                rows.add(toggleRow("Cost to max","Show the remaining powder cost to max the perk.",total,
                    ()->UnsClient.STATS.setFlag("hotmTotalLeft",!total)));
            }
            case 47 -> {
                rows.add(profitItemPicker());
                boolean bazaar=UnsClient.STATS.flag("profitTrackerBazaar",true);
                rows.add(toggleRow("Compare Bazaar prices","Use the higher of instant sell and NPC prices. Turn off for NPC only.",bazaar,
                    ()->UnsClient.STATS.setFlag("profitTrackerBazaar",!bazaar)));
                boolean background=UnsClient.STATS.flag("profitTrackerBackground",true);
                rows.add(toggleRow("HUD background","Show the normal panel border and background.",background,
                    ()->UnsClient.STATS.setFlag("profitTrackerBackground",!background)));
                rows.add(actionRow("Position and size","Move the profit tracker in the HUD editor.","Open HUD editor",false,this::openHudEditor));
            }
            case 45 -> rows.add(noteRow("Drill tooltip cleanup","Shows the installed fuel tank, drill engine and upgrade module in one compact section.",
                "Items without an installed part are labeled Not Installed."));
            case 42 -> {
                boolean ring=UnsClient.STATS.flag("petDisplayRing",true);
                rows.add(toggleRow("XP ring around pet","Show a circular XP progress ring around the pet icon.",ring,
                    ()->UnsClient.STATS.setFlag("petDisplayRing",!ring)));
                boolean background=UnsClient.STATS.flag("petDisplayBackground",true);
                rows.add(toggleRow("HUD background","Show the themed panel behind the pet text and XP bar.",background,
                    ()->UnsClient.STATS.setFlag("petDisplayBackground",!background)));
                boolean bar=UnsClient.STATS.flag("petDisplayBar",true);
                rows.add(toggleRow("XP progress bar","Show the horizontal XP bar below the pet text.",bar,
                    ()->UnsClient.STATS.setFlag("petDisplayBar",!bar)));
                rows.add(actionRow("Position and size","Move or scale the pet display in the HUD editor.","Open HUD editor",false,this::openHudEditor));
            }
            case 40 -> {
                boolean names=UnsClient.STATS.flag("storageCustomNames",true),preview=UnsClient.STATS.flag("storageContentPreview",true);
                rows.add(toggleRow("Custom storage names","Rename backpacks and Ender Chest pages. Names are saved separately for each SkyBlock profile.",names,()->UnsClient.STATS.setFlag("storageCustomNames",!names)));
                rows.add(toggleRow("Content previews","Show synced items when hovering a page in Storage.",preview,()->UnsClient.STATS.setFlag("storageContentPreview",!preview)));
                rows.add(noteRow("Rename a page","Open Storage and hover a backpack or Ender Chest page, then press R or click Rename. You can also press R inside an opened backpack or Ender Chest page.","Save keeps the name; Reset or a blank name restores the original. Names also appear in ME Terminal locations. This does not rename items on the server."));
            }
            case 39 -> {
                boolean textOnly=UnsClient.STATS.flag("fishingTimerTextOnly",false);
                rows.add(toggleRow("Text only","Show the fishing timer as colored text without a panel or border.",textOnly,
                    ()->UnsClient.STATS.setFlag("fishingTimerTextOnly",!textOnly)));
                rows.add(noteRow("Text colors","The FISHING label uses your accent color.",
                    "The timer uses your HUD text color."));
            }
            case 41 -> {
                boolean leftClickOpen=UnsClient.STATS.flag("treasureChestLeftClickOpen",false);
                rows.add(toggleRow("Left-click opens chests","Replace one left-click with right-click on chests, only in Crystal Hollows.",leftClickOpen,
                    ()->UnsClient.STATS.setFlag("treasureChestLeftClickOpen",!leftClickOpen)));
                rows.add(colorRow("Lock marker color","treasureChestColor",7));
                rows.add(colorRow("Chest highlight color","treasureChestHighlightColor",0));
                boolean tracers=UnsClient.STATS.flag("treasureChestTracers",true);
                rows.add(toggleRow("Chest tracers","Draw a line from the crosshair to each tracked chest.",tracers,
                    ()->UnsClient.STATS.setFlag("treasureChestTracers",!tracers)));
                boolean distance=UnsClient.STATS.flag("treasureChestDistance",true);
                rows.add(toggleRow("Chest distance","Show whole meters below each tracked chest.",distance,
                    ()->UnsClient.STATS.setFlag("treasureChestDistance",!distance)));
                rows.add(noteRow("How to use","Look at a treasure chest to reveal the lock marker.",
                    "The marker follows the server's lock-picking particles."));
            }
            case 37 -> {
                boolean inventorySearch=UnsClient.STATS.flag("inventoryItemSearch",true);
                rows.add(toggleRow("Inventory search box","Show a search box below your inventory. Matching item names or lore are highlighted green.",inventorySearch,
                    ()->UnsClient.STATS.setFlag("inventoryItemSearch",!inventorySearch)));
                boolean inventoryButton=UnsClient.STATS.flag("itemSearchInventoryButton",true);
                rows.add(toggleRow("Inventory ME button","Show an ME Terminal button beside the recipe book in your inventory.",inventoryButton,
                    ()->UnsClient.STATS.setFlag("itemSearchInventoryButton",!inventoryButton)));
                boolean doubleClickOpen=UnsClient.STATS.flag("itemSearchDoubleClickOpen",true);
                rows.add(toggleRow("Double-click to open largest location","Open the accessible location holding the most of the selected item.",
                    doubleClickOpen,()->UnsClient.STATS.setFlag("itemSearchDoubleClickOpen",!doubleClickOpen)));
                rows.add(actionRow("Search items","Find items in your synced storage.","Open search",true,()->{
                    if(SkyblockContext.onSkyblock(minecraft)) minecraft.gui.setScreen(new ItemSearchScreen(this));
                }));
                String key=itemSearchBinding?"Press a key or mouse button":UnsClient.itemSearchKey.isUnbound()?"Not bound":UnsClient.itemSearchKey.getTranslatedKeyMessage().getString();
                rows.add(keyRow("Open item search","Optional keybind. You can also use /uns items.",key,itemSearchBinding,
                    ()->itemSearchBinding=true,()->setItemSearchKey(InputConstants.UNKNOWN)));
                rows.add(noteRow("Storage sync","Items appear after their storage has been visited or synced.",
                    "Island chests are recorded locally when opened on your own island."));
                boolean bazaar=UnsClient.STATS.flag("itemSearchBazaar",false);
                rows.add(toggleRow("Use Bazaar prices","Off by default; use NPC sell prices for Ironman.",bazaar,
                    ()->UnsClient.STATS.setFlag("itemSearchBazaar",!bazaar)));
                for(var source:ItemSearchData.Source.values()) {
                    boolean enabled=source.enabled();
                    rows.add(toggleRow(source.label,"Include "+source.label+" in search results.",enabled,
                        ()->UnsClient.STATS.setFlag("itemSearch."+source.name(),!enabled)));
                }
            }
            case 36 -> {
                rows.add(colorRow("Chest and tracer color","metalDetectorColor",7));
                for(String[] setting:new String[][]{
                    {"metalDetectorHud","Status HUD","Show search progress using the selected HUD design.","true"},
                    {"metalDetectorOutlines","Chest outlines","Outline treasure blocks through walls.","true"},
                    {"metalDetectorTracers","Chest tracer","Draw a guidance line to the located chest, including offscreen.","true"},
                    {"metalDetectorPossibles","Possible chest markers","Show candidates once only a few remain.","true"},
                    {"metalDetectorPossibleTracers","Trace possible chests","Also draw lines while several possible chests remain.","false"},
                    {"metalDetectorDistance","Chest distance","Show whole-meter distances beside chest markers.","true"},
                    {"metalDetectorCoordinates","Show coordinates","Include chest coordinates in the status HUD.","false"},
                    {"metalDetectorSound","Found sound","Play a short pling when a chest is located.","false"},
                    {"metalDetectorChatProgress","Search updates in chat","Report changes to the possible chest count.","false"},
                    {"metalDetectorSneakReset","Sneak-right-click reset","Reset with the detector without blocking its normal use.","true"}
                }){
                    boolean value=UnsClient.STATS.flag(setting[0],Boolean.parseBoolean(setting[3]));
                    rows.add(toggleRow(setting[1],setting[2],value,()->UnsClient.STATS.setFlag(setting[0],!value)));
                }
                rows.add(choicesRow("Candidate marker limit","Keep the world view clear while the search is broad.",new String[]{"1","3","5","8"},
                    UnsClient.STATS.option("metalDetectorCandidateLimit",3,4),i->UnsClient.STATS.setOption("metalDetectorCandidateLimit",i)));
                rows.add(actionRow("Position and size","Move and resize the status card.","HUD editor",false,this::openHudEditor));
                rows.add(actionRow("Restart search","Discard old detector readings and try again.","Reset",false,MetalDetectorSolver::reset));
                rows.add(noteRow("Finding treasure","Stand still briefly with the detector, move, then stand still again.",
                    "Search works without a Keeper; a loaded Keeper makes it faster."));
            }
            case 34 -> partyRows(rows);
            case 2 -> {
                rows.add(colorRow("Marker color","commissionMarkerColor",7));
                boolean box=WaypointStyle.showBox();
                rows.add(toggleRow("Waypoint label background","Show a box behind the marker name and distance.",box,
                    ()->UnsClient.STATS.setFlag("waypointBox",!box)));
                boolean names=UnsClient.STATS.flag("commissionMarkerNames",false);
                rows.add(toggleRow("Show commission name","Include the matching commission in each marker label.",names,
                    ()->UnsClient.STATS.setFlag("commissionMarkerNames",!names)));
            }
            case 3 -> {
                rows.add(colorRow("Marker color","emissaryMarkerColor",7));
                rows.add(choicesRow("Visibility","When to show markers",new String[]{"Always","After completion"},
                    UnsClient.STATS.emissariesOnlyDone()?1:0,i->UnsClient.STATS.setEmissariesOnlyDone(i==1)));
                boolean closest=UnsClient.STATS.flag("emissaryClosest",false);
                rows.add(toggleRow("Closest only","Show the nearest emissary to your position.",closest,
                    ()->UnsClient.STATS.setFlag("emissaryClosest",!closest)));
                boolean box=WaypointStyle.showBox();
                rows.add(toggleRow("Waypoint label background","Show a box behind the marker name and distance.",box,
                    ()->UnsClient.STATS.setFlag("waypointBox",!box)));
            }
            case 4 -> {
                boolean notification=UnsClient.STATS.flag("fetchurNotification",false);
                rows.add(toggleRow("Use drop card","Show Fetchur's answer as a card instead of chat.",notification,
                    ()->UnsClient.STATS.setFlag("fetchurNotification",!notification)));
                rows.add(choicesRow("Card duration","How long the Fetchur card stays visible.",new String[]{"2 sec","3 sec","4 sec"},
                    UnsClient.STATS.option("fetchurCardDuration",1,3),i->UnsClient.STATS.setOption("fetchurCardDuration",i)));
            }
            case 5 -> {
                boolean notification=UnsClient.STATS.flag("puzzlerNotification",false);
                rows.add(toggleRow("Use drop card","Show the Puzzler coordinates as a card instead of chat.",notification,
                    ()->UnsClient.STATS.setFlag("puzzlerNotification",!notification)));
                rows.add(choicesRow("Card duration","How long the Puzzler card stays visible.",new String[]{"2 sec","3 sec","4 sec"},
                    UnsClient.STATS.option("puzzlerCardDuration",1,3),i->UnsClient.STATS.setOption("puzzlerCardDuration",i)));
            }
            case 6 -> rows.add(colorRow("HUD color","commissionHudColor",7));
            case 7 -> rows.add(colorRow("HUD color","powderHudColor",7));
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
            case 13 -> {
                for(var bar:VisualFeatures.BARS) rows.add(colorRow(bar.label+" color",bar.key,bar.defaultColor));
                rows.add(actionRow("Position and size","Move and resize each bar in the HUD editor.","Open HUD editor",false,this::openHudEditor));
            }
            case 14 -> rows.add(stepSlider("raritySize","Highlight size","Size of the rarity background behind each item.",
                2,5,i->(50+25*i)+"%"));
            case 15 -> {
                boolean item=UnsClient.STATS.flag("thirdPersonItem",false);
                rows.add(toggleRow("Render held items","Keep the held item visible while your body is hidden.",item,
                    ()->UnsClient.STATS.setFlag("thirdPersonItem",!item)));
                boolean crosshair=UnsClient.STATS.flag("thirdPersonCrosshair",false);
                rows.add(toggleRow("Show crosshair","Keep the crosshair visible while your player is hidden in third person.",crosshair,
                    ()->UnsClient.STATS.setFlag("thirdPersonCrosshair",!crosshair)));
            }
            case 16 -> {
                rows.add(colorRow("Title color","abilityColor",7));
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
                boolean card=UnsClient.STATS.flag("abilityCard",false);
                boolean title=UnsClient.STATS.flag("abilityTitle",!card);
                rows.add(toggleRow("Center-screen title","Show the large ability-ready message in the middle of the screen.",title,
                    ()->UnsClient.STATS.setFlag("abilityTitle",!title)));
                rows.add(toggleRow("Notification card","Show ability-ready alerts in the shared card. Both outputs can be enabled.",card,
                    ()->UnsClient.STATS.setFlag("abilityCard",!card)));
                boolean chat=UnsClient.STATS.flag("abilityChat",true);
                rows.add(toggleRow("Chat message","Show the local Uns message when an ability is ready.",chat,
                    ()->UnsClient.STATS.setFlag("abilityChat",!chat)));
            }
            case 12,28 -> {
                EntityGlow rule=EntityGlow.module(index);
                rows.add(colorRow("Outline color",rule.colorKey,rule.defaultColor));
            }
            case 17,60 -> {
                EntityGlow rule=EntityGlow.module(index);
                rows.add(textListRow(rule.namesKey,"Mob names","Comma-separated names.",rule.defaultNames,
                    "Zealot, Shellwise"));
                rows.add(textListRow(rule.typesKey,"Mob types","Comma-separated IDs.","","enderman, cave_spider"));
                boolean exact=UnsClient.STATS.flag(rule.exactKey,false);
                rows.add(toggleRow("Exact name match","Use the full name. Mob types always match exactly.",exact,
                    ()->UnsClient.STATS.setFlag(rule.exactKey,!exact)));
                rows.add(colorRow(rule==EntityGlow.GLOW?"Glow color":"Outline color",rule.colorKey,rule.defaultColor));
                rows.add(noteRow("SkyBlock mobs","A match in either list is enough. Leave a list blank to ignore it.",
                    "Outline takes priority over Glow when both match."));
            }
            case 18 -> {
                rows.add(choicesRow("Camera distance","Scroll to adjust while freelook is active.",
                    new String[]{"2","4","6","8","12","16","20"},
                    UnsClient.STATS.option("freelookDistance",1,7),i->UnsClient.STATS.setOption("freelookDistance",i)));
                String key=freelookBinding?"Press a key":UnsClient.freelookKey.isUnbound()?"Not bound":
                    UnsClient.freelookKey.getTranslatedKeyMessage().getString();
                rows.add(keyRow("Toggle key","Optional key to turn freelook on or off.",key,freelookBinding,
                    ()->freelookBinding=true,()->setFreelookKey(InputConstants.UNKNOWN)));
                rows.add(noteRow("Camera controls","The mouse orbits the player independently of player rotation.",
                    "The camera passes through blocks. Scroll to adjust the distance."));
            }
            case 20 -> {
                if(dialogPage==LOCATION_PAGE) {
                    boolean filter=UnsClient.STATS.flag("slayer.locationFilter",false);
                    rows.add(toggleRow("Only selected locations",filter?"Checked islands include every area on that island.":
                        "Active everywhere. Checking a location turns this filter on.",filter,
                        ()->UnsClient.STATS.setFlag("slayer.locationFilter",!filter)));
                    rows.add(locationDropdown());
                } else if(dialogPage<5) {
                    for(String[] t:SLAYER_PAGES[dialogPage]) rows.add(slayerToggle(t[0],t[1],t[2]));
                    if(dialogPage==4) rows.add(choicesRow("Healing threshold","Health in hearts.",
                        new String[]{"1","2","3","4","5","6","7","8","9","10"},
                        UnsClient.STATS.option("slayerHealThreshold",3,10),i->UnsClient.STATS.setOption("slayerHealThreshold",i)));
                } else rows.add(colorRow("Slayer highlight color","slayerColor",7));
            }
            case 21 -> {
                boolean card=UnsClient.STATS.flag("dropCard",true);
                rows.add(toggleRow("On-screen alerts","Display matching rare drops using the selected style.",card,
                    ()->{UnsClient.STATS.setFlag("dropCard",!card);DropAlerts.displayChanged();}));
                rows.add(choicesRow("Display style","Title replaces the drop card with item text and its total value in parentheses.",new String[]{"Notification card","Title"},UnsClient.STATS.option("dropDisplayMode",1,2),i->{UnsClient.STATS.setOption("dropDisplayMode",i);DropAlerts.displayChanged();}));
                if(UnsClient.STATS.option("dropDisplayMode",1,2)==1) {
                    rows.add(choicesRow("Title price","Value the full quantity shown in the title.",new String[]{"NPC sell","Bazaar instant sell"},UnsClient.STATS.option("dropPriceSource",0,2),i->{UnsClient.STATS.setOption("dropPriceSource",i);DropAlerts.displayChanged();}));
                    boolean animated=UnsClient.STATS.flag("dropTitleAnimation",true);
                    rows.add(toggleRow("Animate drop titles","Fade and slide in with a soft pop, then fade upward when the title expires.",animated,()->UnsClient.STATS.setFlag("dropTitleAnimation",!animated)));
                } else {
                    boolean animated=UnsClient.STATS.flag("dropCardAnimation",true);
                    rows.add(toggleRow("Animate drop notifications","Fade and softly pop the whole drop card into place. On by default.",animated,()->UnsClient.STATS.setFlag("dropCardAnimation",!animated)));
                }
                rows.add(choicesRow("Minimum rarity","Show this tier and above; pets and crops count as Rare.",
                    new String[]{"Rare+","Very rare+","Crazy rare+","Insane only"},
                    UnsClient.STATS.option("dropMinimumRarity",0,4),i->UnsClient.STATS.setOption("dropMinimumRarity",i)));
                rows.add(dropIgnoreRow());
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
            case 22 -> {
                rows.add(colorRow("HUD color","cooldownHudColor",7));
                rows.add(noteRow("Cooldown detection","Uses server cooldowns or item ability lore when used.",
                    "The item must remain in your inventory to show its model."));
            }
            case 23 -> {
                rows.add(eventPicker());
                for(var warning:DonExpressoTimer.WARNINGS) {
                    boolean enabled=UnsClient.STATS.flag(warning.setting(),true);
                    rows.add(toggleRow("Don Expresso · "+warning.label(),"Warn once when the event boss bar reaches this time.",enabled,
                        ()->UnsClient.STATS.setFlag(warning.setting(),!enabled)));
                }
                boolean sound=UnsClient.STATS.flag("donExpressoSound",true);
                rows.add(toggleRow("Don Expresso sound","Play the Wither hit sound when a selected warning fires.",sound,
                    ()->UnsClient.STATS.setFlag("donExpressoSound",!sound)));
                rows.add(alertSoundVolumeRow("Don Expresso sound volume","donExpressoSoundVolume",1000));
                String[] reminderSettings={"eventReminder10Min","eventReminder5Min","eventReminder1Min","eventReminderAtStart"};
                String[] reminderLabels={"10 minutes before","5 minutes before","1 minute before","At event start"};
                for(int i=0;i<reminderSettings.length;i++) {
                    String setting=reminderSettings[i];
                    boolean enabled=UnsClient.STATS.flag(setting,i==1);
                    rows.add(toggleRow(reminderLabels[i],"Show an event card at this reminder time.",enabled,
                        ()->UnsClient.STATS.setFlag(setting,!enabled)));
                }
                rows.add(choicesRow("Card duration","How long the event card stays visible.",new String[]{"2 sec","3 sec","4 sec"},
                    UnsClient.STATS.option("eventCardDuration",1,3),i->UnsClient.STATS.setOption("eventCardDuration",i)));
                rows.add(noteRow("Event calendar","Loads the public event schedule from hysky.de while on SkyBlock.",
                    "Reminders are independent of all other notification modules."));
            }
            case 24 -> {
                boolean chat=UnsClient.STATS.flag("forgeReminderChat",true);
                rows.add(toggleRow("Chat reminders","Repeat ready-item reminders in chat; the default interval is 1 minute.",chat,
                    ()->UnsClient.STATS.setFlag("forgeReminderChat",!chat)));
                boolean cards=UnsClient.STATS.flag("forgeReminderCards",true);
                rows.add(toggleRow("Sliding notifications","One bottom-right card per item; matching completions update its count and timer.",cards,
                    ()->UnsClient.STATS.setFlag("forgeReminderCards",!cards)));
                rows.add(choicesRow("Notification duration","How long each card stays before sliding away.",new String[]{"3 seconds","4 seconds","5 seconds","6 seconds"},
                    UnsClient.STATS.option("forgeCardDuration",1,4),i->UnsClient.STATS.setOption("forgeCardDuration",i)));
                rows.add(choicesRow("Notification style","Follow default uses the global HUD design.",new String[]{"Follow default","Larp Client","Minecraft Light","Minecraft Dark","Clear Glass"},
                    UnsClient.STATS.option("forgeCardDesign",0,5),i->UnsClient.STATS.setOption("forgeCardDesign",i)));
                boolean motion=UnsClient.STATS.flag("forgeCardAnimation",true);
                rows.add(toggleRow("Slide animation","Slide in from the right, then slide back out.",motion,
                    ()->UnsClient.STATS.setFlag("forgeCardAnimation",!motion)));
                boolean lobby=UnsClient.STATS.flag("forgeReminderResendLobby",true);
                rows.add(toggleRow("Remind on lobby change","Resend ready Forge items after switching lobbies, even before the repeat interval.",lobby,
                    ()->UnsClient.STATS.setFlag("forgeReminderResendLobby",!lobby)));
                rows.add(noteRow("Sync Forge slots","Open your Forge menu once to sync items and their completion times.",
                    "Ready-slot reminders then work across SkyBlock, even without a Forge tab widget."));
                rows.add(sliderRow("Reminder interval","Repeat chat and slide notifications while at least one Forge slot is ready.",
                    UnsClient.STATS.option("forgeReminderDelay",1,30)+" min",
                    (UnsClient.STATS.option("forgeReminderDelay",1,30)-1)/29f,
                    t->UnsClient.STATS.setOption("forgeReminderDelay",1+Math.round(29*t))));
                rows.add(choicesRow("Action","Add clickable actions to the chat reminder.",
                    new String[]{"Warp to Forge","Call Fred","Both"},UnsClient.STATS.option("forgeReminderAction",0,3),
                    i->UnsClient.STATS.setOption("forgeReminderAction",i)));
                boolean busy=UnsClient.STATS.flag("forgeReminderBusy",false);
                rows.add(toggleRow("Pause while busy","Skip reminders in Dungeons, Mineshafts, Kuudra, Dark Auction, Rift and Safari.",
                    busy,()->UnsClient.STATS.setFlag("forgeReminderBusy",!busy)));
            }
            case 25 -> rows.add(choicesRow("Card duration","How long a new Fire Sale card stays visible.",
                new String[]{"2 sec","3 sec","4 sec"},UnsClient.STATS.option("fireSaleCardDuration",1,3),
                i->UnsClient.STATS.setOption("fireSaleCardDuration",i)));
            case 27 -> {
                float size=UnsClient.STATS.hudScale(10);
                rows.add(sliderRow("Fuel warning size","Scale just the drill card from 100% to 300%.",
                    Math.round(size*100)+"%",(size-1)/2,t->UnsClient.STATS.setHudScale(10,1+Math.round(t*200)/100f)));
                boolean sound=UnsClient.STATS.flag("drillFuelSound",true);
                rows.add(toggleRow("Drill fuel sound","Play the angry villager sound when a fuel warning appears.",sound,
                    ()->UnsClient.STATS.setFlag("drillFuelSound",!sound)));
                rows.add(alertSoundVolumeRow("Drill fuel sound volume","drillFuelSoundVolume"));
                rows.add(actionRow("Drill fuel card","Selecting a low drill warns once every 15 seconds.","Open HUD editor",false,this::openHudEditor));
                for(int threshold:new int[]{75,50,25,10,5,0}) {
                    int level=threshold;
                    boolean warning=UnsClient.STATS.flag("fuelWarning"+level,true);
                    rows.add(toggleRow(level+"% fuel remaining","Show a card when your drill reaches this fuel level.",
                        warning,()->UnsClient.STATS.setFlag("fuelWarning"+level,!warning)));
                }
            }
            case 31 -> {
                rows.add(textListRow("sackNotificationItems","Item names",
                    "Comma-separated item names to watch.","Glossy Gemstone",
                    "Example: Glossy Gemstone, Enchanted Sugar Cane"));
            }
            case 33 -> {
                boolean bazaar=UnsClient.STATS.flag("sackValueBazaar",false);
                rows.add(toggleRow("Use Bazaar prices","Off by default; use NPC sell prices for Ironman.",bazaar,
                    ()->UnsClient.STATS.setFlag("sackValueBazaar",!bazaar)));
                boolean shortPrices=UnsClient.STATS.flag("sackValueShortPrices",false);
                rows.add(toggleRow("Short prices","Show values like 3.2m and 750k.",shortPrices,
                    ()->UnsClient.STATS.setFlag("sackValueShortPrices",!shortPrices)));
                boolean hideZero=UnsClient.STATS.flag("sackValueHideZero",true);
                rows.add(toggleRow("Hide items with no price","Keep the value panel focused on priced items.",hideZero,
                    ()->UnsClient.STATS.setFlag("sackValueHideZero",!hideZero)));
            }
            case 32 -> {
                rows.add(textListRow("completedCommissionText","Title text",
                    "Text shown when a commission completes.","COMMISSION COMPLETE!",
                    "Example: Commission Complete!"));
                rows.add(colorRow("Title color","completedCommissionColor",1));
                rows.add(choicesRow("Title scale","Scale from 100% to 300%.",
                    new String[]{"100%","125%","150%","175%","200%","225%","250%","275%","300%"},
                    UnsClient.STATS.option("completedCommissionScale",0,9),
                    i->UnsClient.STATS.setOption("completedCommissionScale",i)));
                boolean sound=UnsClient.STATS.flag("completedCommissionSound",false);
                rows.add(toggleRow("Play sound","Play a sound when the completion title appears.",sound,
                    ()->UnsClient.STATS.setFlag("completedCommissionSound",!sound)));
                int soundType=UnsClient.STATS.option("completedCommissionSoundType",2,AbilityReady.SOUNDS.length);
                rows.add(stepperRow("Sound","Choose and preview the completion sound.",AbilityReady.SOUNDS[soundType],
                    ()->changeCommissionSound(soundType-1),()->changeCommissionSound(soundType+1),
                    ()->AbilityReady.playSound(soundType)));
            }
            default -> rows.add(infoRow("Module settings","This module has no extra options."));
        }
        return rows;
    }
    private Row alertSoundVolumeRow(String label,String key) {
        return alertSoundVolumeRow(label,key,600);
    }
    private void etherwarpRows(List<Row> rows) {
        rows.add(choicesRow("Highlight style","Larp Client landing-block preview.",new String[]{"Filled","Outline","Both"},UnsClient.STATS.option("etherwarp.style",0,3),v->UnsClient.STATS.setOption("etherwarp.style",v)));
        for(String[] color:new String[][]{{"fillCorrect","Valid fill"},{"fillWrong","Invalid fill"},{"outlineCorrect","Valid outline"},{"outlineWrong","Invalid outline"}}) {
            String key="etherwarp."+color[0];
            rows.add(choicesRow(color[1],"Original uses Larp Client's green/red colors.",new String[]{"Original","Teal","Orange","Red","Purple","Cyan","Green","White","Client theme","Pink"},UnsClient.STATS.option(key,0,10),v->UnsClient.STATS.setOption(key,v)));
        }
        for(String[] setting:new String[][]{{"soundEnabled","Warp sound"},{"pinglessSound","Play sound immediately"},{"cancelSound","Mute original warp sound"}}) {
            String key="etherwarp."+setting[0];boolean value=UnsClient.STATS.flag(key,setting[0].equals("pinglessSound"));
            rows.add(toggleRow(setting[1],"Configure Etherwarp's sound feedback.",value,()->UnsClient.STATS.setFlag(key,!value)));
        }
        rows.add(textListRow("etherwarp.sound","Sound ID","Choose a registered Minecraft sound.","minecraft:block.note_block.pling","Example: minecraft:block.note_block.pling"));
        rows.add(sliderRow("Sound volume","From 0% to 500%.",UnsClient.STATS.option("etherwarp.volume",100,501)+"%",UnsClient.STATS.option("etherwarp.volume",100,501)/500f,v->UnsClient.STATS.setOption("etherwarp.volume",Math.round(v*500))));
        rows.add(sliderRow("Sound pitch","From 0% to 200%.",UnsClient.STATS.option("etherwarp.pitch",100,201)+"%",UnsClient.STATS.option("etherwarp.pitch",100,201)/200f,v->UnsClient.STATS.setOption("etherwarp.pitch",Math.round(v*200))));
    }
    private void shortcutRows(List<Row> rows) {
        rows.add(noteRow("Commands on keys","Add an entry, choose a keyboard key or mouse button, and enter a command.","Example: bind G to /warp forge. Runs once per press while playing SkyBlock."));
        if(CommandKeybinds.count()<64) rows.add(actionRow("Add command keybind","Create a configurable key and command entry.","Add",false,CommandKeybinds::add));
        for(int n=0;n<CommandKeybinds.count();n++) {
            final int i=n;
            rows.add(moduleKeyRow(CommandKeybinds.binding(i),"Keybind "+(i+1),"Choose a key or mouse button. Clear it to leave this entry unbound."));
            rows.add(textListRow("shortcut."+i+".message","Command "+(i+1),"Command to run when this key is pressed.","","Example: /warp forge"));
            rows.add(actionRow("Remove keybind "+(i+1),"Delete this key and command entry.","Remove",true,()->CommandKeybinds.remove(i)));
        }
    }
    private void kuudraRows(List<Row> rows) {
        rows.add(noteRow("Larp Client Kuudra","Individual features are off until you enable them.","Fresh Tools and boss health can be moved in the HUD editor."));
        for(var f:KuudraTools.features()) {
            String title=switch(f.name) {
                case "kuudraHitbox" -> "Kuudra hitbox";
                case "supplyHighlight" -> "Supply beacons";
                case "dropOffHighlight" -> "Drop-off beacons";
                case "buildPileHighlight" -> "Build pile beacons";
                case "preMessage" -> "Announce missing supplies";
                case "cratePriority" -> "Crate priority";
                case "freshTimer" -> "Fresh Tools announcement";
                case "shopCleaner" -> "Clean perk shop";
                case "kuudraChestValue" -> "Loot chest value";
                default -> "Vesuvius loot helper";
            };
            String detail=switch(f.name) {
                case "preMessage" -> "Send a party message when your pre or next supply is missing.";
                case "cratePriority" -> "Show the correct pickup in response to missing-supply party messages.";
                case "shopCleaner" -> "Hide and block irrelevant perk-shop entries.";
                case "vesuviusSolver" -> "Mark unopened, rerolled and opened runs, tiers and the best valued chest.";
                case "kuudraChestValue" -> "Value the chest contents after key cost and configured discounts.";
                default -> "Use Larp Client's "+title.toLowerCase(Locale.ROOT)+" behavior in Kuudra.";
            };
            rows.add(toggleRow(title,detail,f.selected(),()->f.set(!f.selected())));
            for(var setting:dev.uns.client.kuudra.KuudraCompat.SETTINGS) {
                if(!setting.key.startsWith(f.key()+".")) continue;
                String name=setting.key.substring(f.key().length()+1).replaceAll("([a-z])([A-Z])","$1 $2");
                name=Character.toUpperCase(name.charAt(0))+name.substring(1);
                if(setting instanceof dev.uns.client.kuudra.KuudraCompat.SettingBool value)
                    rows.add(toggleRow(name,"Configure "+title+".",value.value(),()->value.set(!value.value())));
                else if(setting instanceof dev.uns.client.kuudra.KuudraCompat.SettingString value)
                    rows.add(textListRow(value.key,name,"Message to send when Fresh Tools activates.",value.initial,"Example: /pc FRESH!"));
                else if(setting instanceof dev.uns.client.kuudra.KuudraCompat.SettingInt value)
                    rows.add(sliderRow(name,"Pet Crimson Essence bonus percentage.",value.value()+"%",value.value()/100f,v->value.set(Math.round(v*100))));
                else if(setting instanceof dev.uns.client.kuudra.KuudraCompat.SettingDouble value)
                    rows.add(sliderRow(name,"Chest value for the high-profit highlight.",String.format(Locale.US,"%,.0f",value.value()),(float)(value.value()/50_000_000d),v->value.set(Math.round(v*50)*1_000_000d)));
                else if(setting instanceof dev.uns.client.kuudra.KuudraCompat.SettingEnum<?> value)
                    rows.add(choicesRow(name,"Configure "+title+".",Arrays.stream(value.choices).map(Object::toString).toArray(String[]::new),value.value().ordinal(),value::select));
                else if(setting instanceof dev.uns.client.kuudra.KuudraCompat.SettingColor value) {
                    String[] colors={"Original","Teal","Orange","Red","Purple","Cyan","Green","White","Client theme","Pink"};
                    rows.add(choicesRow(name,"Keep the original transparency and choose a color.",colors,UnsClient.STATS.option(value.key+".palette",0,colors.length),i->{
                        UnsClient.STATS.setOption(value.key+".palette",i);
                        value.set(i==0?value.initial.argb():(value.initial.argb()&0xff000000)|(VisualFeatures.color(i-1)&0xffffff));
                    }));
                }
            }
        }
        for(String[] option:new String[][]{{"freshHud","Fresh Tools HUD"},{"showHealth","Kuudra health HUD"},{"showDps","Infernal team DPS"},{"background","HUD background"},{"marketPrices","Bazaar / auction values"}}) {
            String key="kuudra."+option[0];boolean on=UnsClient.STATS.flag(key,false);
            rows.add(toggleRow(option[1],option[0].equals("marketPrices")?"Off uses NPC prices for Ironman. On uses Bazaar and auction prices.":"Configure the Kuudra HUD.",on,()->UnsClient.STATS.setFlag(key,!on)));
        }
    }
    private void equipmentPresetRows(List<Row> rows) {
        rows.add(noteRow("Activity presets","Save your equipped pet, armor and equipment for each activity. Reminders never equip or swap items.","Open Pets and Equipment once to sync them. Entering an activity waits four seconds and sends one reminder if the saved loadout differs."));
        int selected=UnsClient.STATS.option("equipmentPresetEditor",0,EquipmentReminders.ACTIVITIES.length);
        rows.add(choicesRow("Activity","Choose which preset to edit.",EquipmentReminders.ACTIVITIES,selected,i->UnsClient.STATS.setOption("equipmentPresetEditor",i)));
        String activity=EquipmentReminders.ACTIVITIES[selected],key=EquipmentReminders.key(activity);
        boolean on=UnsClient.STATS.flag(key+"enabled",false);
        rows.add(toggleRow("Use "+activity+" preset","Only this activity's saved preset is checked.",on,()->UnsClient.STATS.setFlag(key+"enabled",!on)));
        rows.add(actionRow("Save current loadout","Save your currently equipped pet, armor and synced equipment for "+activity+".","Save equipped",true,()->EquipmentReminders.capture(activity)));
        rows.add(textListRow(key+"pet","Expected pet","Pet name or ID. Leave blank to skip the pet check.","","Example: Elephant"));
        rows.add(textListRow(key+"armor","Expected armor","Comma-separated SkyBlock item IDs. Leave blank to skip armor.","","Example: SORROW_HELMET, SORROW_CHESTPLATE"));
        rows.add(textListRow(key+"equipment","Expected equipment","Comma-separated IDs for worn necklace, cloak, belt or gloves.","","Example: GLOSSY_MINERAL_NECKLACE, GLOSSY_MINERAL_CLOAK"));
        rows.add(actionRow("Clear "+activity+" preset","Remove its saved expectations and turn off that preset.","Clear preset",false,()->EquipmentReminders.clear(activity)));
        boolean chat=UnsClient.STATS.flag("equipmentReminderChat",true),card=UnsClient.STATS.flag("equipmentReminderCard",true);
        rows.add(toggleRow("Chat reminder","Send a normal UNS chat message.",chat,()->UnsClient.STATS.setFlag("equipmentReminderChat",!chat)));
        rows.add(toggleRow("On-screen reminder","Also show a notification card when the inventory is closed.",card,()->UnsClient.STATS.setFlag("equipmentReminderCard",!card)));
    }
    private void miningPreviewRows(List<Row> rows,int index) {
        boolean spread=index==MiningAreaOverlays.SPREAD_MODULE;
        boolean sweep=index==SweepOverlay.MODULE;
        String key=sweep?"sweepOverlay":spread?"miningSpreadOverlay":"pickobulusArea";
        if(sweep) rows.add(noteRow("Foraging Sweep preview","Uses your Sweep stat and Larp Client's connected-log and wood threshold rules.",
            "Enable Sweep in /tablist, or enter your stat below. Supports the Hub, Park, private island, Galatea and Torrhus Canyon. This is a prediction."));
        else rows.add(noteRow(spread?"Possible spread targets":"Larp Client Pickobulus preview",
            spread?"Shows nearby matching resource blocks, not guaranteed server selections.":"Simulates exposed blocks in scan order, using island-specific rules.",
            spread?"Gemstones use Gemstone Spread and are excluded. Below-feet blocks are excluded while not looking down.":"Requires a tool with Pickobulus. Respects visible geometry; does not mine or change blocks."));
        rows.add(colorRow("Outline color",key+"Color",sweep?5:spread?0:4));
        boolean fill=UnsClient.STATS.flag(key+"Fill",false);
        rows.add(toggleRow("Fill highlighted blocks","Add a faint colored fill inside the outlines.",fill,()->UnsClient.STATS.setFlag(key+"Fill",!fill)));
        rows.add(stepSlider(key+"Opacity","Fill opacity","Transparency of filled blocks.",1,12,i->(5+5*i)+"%"));
        boolean targetFill=UnsClient.STATS.flag(key+"TargetFill",true);
        rows.add(toggleRow("Highlight aimed block","Tint the primary target as well as outlining it.",targetFill,()->UnsClient.STATS.setFlag(key+"TargetFill",!targetFill)));
        if(!spread && !sweep) {
            boolean hideText=UnsClient.STATS.flag("pickobulusAreaHideText",true);
            rows.add(toggleRow("Hide text","Hide the text above the predicted area; keep block highlights visible.",hideText,()->{
                UnsClient.STATS.setFlag("pickobulusAreaHideText",!hideText);
                UnsClient.STATS.setFlag(key+"Label",true);
            }));
        }
        if(sweep) {
            boolean manual=UnsClient.STATS.flag("sweepOverlayManual",false);
            rows.add(toggleRow("Enter Sweep stat manually","Use your entered value instead of the player list.",manual,()->UnsClient.STATS.setFlag("sweepOverlayManual",!manual)));
            if(manual) rows.add(stepSlider("sweepOverlayStat","Sweep stat","Set this to your current Sweep stat; this only changes the preview.",100,10001,Integer::toString));
        } else if(spread) {
            rows.add(stepSlider(key+"Depth","Preview depth","How many connected neighbor steps to preview. This does not change your Mining Spread stat.",1,4,i->(i+1)+" blocks"));
            rows.add(stepSlider(key+"Limit","Maximum highlighted blocks","Cap the preview to keep rendering lightweight.",3,8,i->Integer.toString(16+16*i)));
        } else {
            boolean cooldown=UnsClient.STATS.flag(key+"OnCooldown",true);
            rows.add(toggleRow("Preview while on cooldown","Keep showing the predicted area while the ability recharges.",cooldown,()->UnsClient.STATS.setFlag(key+"OnCooldown",!cooldown)));
        }
    }
    private Row alertSoundVolumeRow(String label,String key,int maximum) {
        int steps=(maximum-100)/25;
        int setting=UnsClient.STATS.option(key,0,steps+1);
        int percent=100+setting*25;
        return sliderRow(label,"Sound volume from 100% to "+maximum+"%.",percent+"%",setting/(float)steps,
            value->UnsClient.STATS.setOption(key,Math.round(value*steps)));
    }
    private void resetConfig(int index) {
        if(index==104) {UnsClient.STATS.setFlag("vanquisherBackground",true);UnsClient.STATS.setFlag("vanquisherProgressBar",true);UnsClient.STATS.setFlag("vanquisherOnlyCrimson",true);HudStyle.setChoice(index,0);return;}
        if(index==96) {UnsClient.STATS.setOption("rareDropLogPrice",0);HudStyle.setChoice(index,0);return;}
        if(index==97) {UnsClient.STATS.setOption("slayerSessionPrice",0);UnsClient.STATS.setFlag("slayerSessionBackground",true);HudStyle.setChoice(index,0);SlayerSessionSummary.reset();return;}
        if(index==98) {UnsClient.STATS.setFlag("fishingHotspotFill",true);UnsClient.STATS.setFlag("fishingHotspotOutline",true);UnsClient.STATS.setOption("fishingHotspotOpacity",FishingHotspots.DEFAULT_OPACITY);FishingHotspots.clear();return;}
        if(index==99) {UnsClient.STATS.setOption("tooltipScrollStep",12);return;}
        if(index==100) {UnsClient.STATS.setFlag("rescueAgentPath",true);UnsClient.STATS.setFlag("rescueHostagePath",true);UnsClient.STATS.setFlag("rescueChroma",true);UnsClient.STATS.setOption("rescueLookAhead",1);UnsClient.STATS.setOption("rescueVariant",0);UnsClient.STATS.setOption("rescueFaction",0);UnsClient.STATS.setTextOption("rescueSolidColor","3C0000FF");RescueSolver.reset();return;}
        if(index==101) {UnsClient.STATS.setTextOption("profileViewerPlayer","");return;}
        if(index==102) {UnsClient.STATS.setFlag("bookLevelNumbers",true);return;}
        if(index==103) {UnsClient.STATS.setFlag("navigationInstant",true);UnsClient.STATS.setFlag("navigationStartEye",false);UnsClient.STATS.setFlag("navigationMarker",true);UnsClient.STATS.setFlag("navigationDistance",true);UnsClient.STATS.setOption("navigationColor",7);Navigation.stop(false);return;}
        if(index==95) {UnsClient.STATS.setOption("chatWaypointColor",4);UnsClient.STATS.setFlag("chatWaypointLine",true);HudStyle.setChoice(index,0);ChatWaypoints.clear(false);return;}
        if(index==92) {
            UnsClient.STATS.setOption("treeRegrowthSeconds",55);UnsClient.STATS.setOption("treeRegrowthRange",48);UnsClient.STATS.setOption("treeRegrowthColor",5);
            UnsClient.STATS.setFlag("treeRegrowthLearn",true);TreeRegrowth.reset();return;
        }
        if(index==93) {UnsClient.STATS.setFlag("equipmentReminderChat",true);UnsClient.STATS.setFlag("equipmentReminderCard",true);return;}
        if(index==94) {
            UnsClient.STATS.setOption("foragingTrackerPrice",0);UnsClient.STATS.setFlag("foragingTrackerBackground",true);UnsClient.STATS.setFlag("foragingTrackerOnlyIslands",true);
            HudStyle.setChoice(index,0);ForagingTracker.reset();return;
        }
        if(index==87) {
            for(String color:new String[]{"fillCorrect","fillWrong","outlineCorrect","outlineWrong"}) UnsClient.STATS.setOption("etherwarp."+color,0);
            UnsClient.STATS.setOption("etherwarp.style",0);UnsClient.STATS.setOption("etherwarp.validColor",5);UnsClient.STATS.setOption("etherwarp.invalidColor",2);
            UnsClient.STATS.setFlag("etherwarp.soundEnabled",false);UnsClient.STATS.setFlag("etherwarp.pinglessSound",true);UnsClient.STATS.setFlag("etherwarp.cancelSound",false);
            UnsClient.STATS.setTextOption("etherwarp.sound","minecraft:block.note_block.pling");UnsClient.STATS.setOption("etherwarp.volume",100);UnsClient.STATS.setOption("etherwarp.pitch",100);return;
        }
        if(index==90) {UnsClient.STATS.setFlag("mouseLockGardenOnly",true);setModuleKey(UnsClient.mouseLockKey,InputConstants.UNKNOWN);return;}
        if(index==85 || index==86 || index==91) {
            String key=index==91?"sweepOverlay":index==85?"miningSpreadOverlay":"pickobulusArea";
            if(index==86) UnsClient.STATS.setFlag("pickobulusAreaHideText",true);
            UnsClient.STATS.setOption(key+"Color",index==91?5:index==85?0:4);
            if(index==91) {UnsClient.STATS.setFlag("sweepOverlayManual",false);UnsClient.STATS.setOption("sweepOverlayStat",100);}
            UnsClient.STATS.setFlag(key+"Fill",false);
            UnsClient.STATS.setOption(key+"Opacity",1);
            UnsClient.STATS.setFlag(key+"Label",true);
            UnsClient.STATS.setFlag(key+"TargetFill",true);
            UnsClient.STATS.setOption(key+"Depth",1);
            UnsClient.STATS.setOption(key+"Limit",3);
            UnsClient.STATS.setFlag(key+"OnCooldown",true);
            return;
        }
        if(index==84) {
            UnsClient.STATS.setFlag("itemPriceBazaarBuy",false);
            UnsClient.STATS.setFlag("itemPriceBazaarSell",false);
            UnsClient.STATS.setFlag("itemPriceNpcSell",true);
            UnsClient.STATS.setFlag("itemInfoMuseum",true);
            return;
        }
        if(index==83) {KuudraTools.reset();HudStyle.setChoice(index,0);return;}
        if(HUD_DESIGN_MODULES.contains(index)) HudStyle.setChoice(index,0);
        if(DungeonTools.isModule(index)) {
            DungeonTools.reset(index);
            resetDungeonDialog();
            if(index==66 && UnsClient.peekRoomsKey!=null) setModuleKey(UnsClient.peekRoomsKey,InputConstants.UNKNOWN);
            return;
        }
        switch(index) {
            case 56 -> {UnsClient.STATS.setOption("customHotbarIconSize",0);UnsClient.STATS.setOption("customHotbarColor",3);UnsClient.STATS.setFlag("customHotbarAnimation",true);UnsClient.STATS.setFlag("customHotbarItemNameBackground",true);UnsClient.STATS.setOption("customHotbarOpacity",70);}
            case 106 -> {UnsClient.STATS.setOption("itemCollectionSeconds",2);UnsClient.STATS.setOption("itemCollectionRows",3);UnsClient.STATS.setFlag("itemCollectionGains",true);UnsClient.STATS.setFlag("itemCollectionLosses",true);ItemCollectionLog.reset();}
            case 55 -> Viewmodel.resetSettings();
            case 65 -> setModuleKey(UnsClient.slotSwapKey,InputConstants.UNKNOWN);
            case 64 -> {
                UnsClient.STATS.resetDianaOptions();
                setModuleKey(UnsClient.dianaWarpKey,InputConstants.UNKNOWN);
                setModuleKey(UnsClient.dianaShareKey,UnsClient.dianaShareKey.getDefaultKey());
                Diana.reset(true);
            }
            case 62 -> {
                UnsClient.STATS.setFlag("redSandDrill",false);
                UnsClient.STATS.setFlag("redSandFilet",false);
                setModuleKey(UnsClient.redSandKey,InputConstants.UNKNOWN);
            }
            case 61 -> {
                ProgrammableFarmer.reset();
                setModuleKey(UnsClient.farmerKey,InputConstants.UNKNOWN);
            }
            case 36 -> {
                for(String key:new String[]{"Hud","Outlines","Tracers","Possibles","Distance","SneakReset"}) UnsClient.STATS.setFlag("metalDetector"+key,true);
                for(String key:new String[]{"PossibleTracers","Coordinates","Sound","ChatProgress"}) UnsClient.STATS.setFlag("metalDetector"+key,false);
                UnsClient.STATS.setOption("metalDetectorColor",7);UnsClient.STATS.setOption("metalDetectorCandidateLimit",3);
                MetalDetectorSolver.reset();
            }
            case 37 -> {
                for(var source:ItemSearchData.Source.values()) UnsClient.STATS.setFlag("itemSearch."+source.name(),true);
                UnsClient.STATS.setFlag("inventoryItemSearch",true);
                setItemSearchKey(InputConstants.UNKNOWN);
            }
            case 2 -> {
                UnsClient.STATS.setFlag("commissionMarkerNames",false);
                UnsClient.STATS.setFlag("waypointBox",true);
                UnsClient.STATS.setOption("commissionMarkerColor",7);
            }
            case 3 -> {
                UnsClient.STATS.setEmissariesOnlyDone(false);UnsClient.STATS.setFlag("emissaryClosest",false);
                UnsClient.STATS.setFlag("waypointBox",true);
                UnsClient.STATS.setOption("emissaryMarkerColor",7);
            }
            case 4 -> {
                UnsClient.STATS.setFlag("fetchurNotification",false);
                UnsClient.STATS.setOption("fetchurCardDuration",1);
            }
            case 5 -> {
                UnsClient.STATS.setFlag("puzzlerNotification",false);
                UnsClient.STATS.setOption("puzzlerCardDuration",1);
            }
            case 6 -> UnsClient.STATS.setOption("commissionHudColor",7);
            case 7 -> UnsClient.STATS.setOption("powderHudColor",7);
            case 9 -> UnsClient.STATS.setClickRate(10);
            case 10 -> UnsClient.STATS.setFlag("blockWrong",true);
            case 13 -> {
                for(var bar:VisualFeatures.BARS) UnsClient.STATS.setOption(bar.key,bar.defaultColor);
            }
            case 14 -> UnsClient.STATS.setOption("raritySize",2);
            case 15 -> {
                UnsClient.STATS.setFlag("thirdPersonItem",false);
                UnsClient.STATS.setFlag("thirdPersonCrosshair",false);
            }
            case 16 -> {
                UnsClient.STATS.setOption("abilityColor",7);UnsClient.STATS.setOption("abilityDuration",1);
                UnsClient.STATS.setOption("abilitySize",1);UnsClient.STATS.setOption("abilitySound",2);
                UnsClient.STATS.setOption("abilityVolume",2);UnsClient.STATS.setFlag("abilityChat",true);
                UnsClient.STATS.setFlag("abilityTitle",true);
                UnsClient.STATS.setFlag("abilityCard",false);
            }
            case 12,17,28,60 -> {
                endTextEdit();
                EntityGlow.module(index).reset();
            }
            case 18 -> UnsClient.STATS.setOption("freelookDistance",1);
            case 20 -> {
                endTextEdit();
                SlayerLocations.clear(false);
                slayerLocationsExpanded=false;
                locationQuery="";
                UnsClient.STATS.setTextOption("slayerCustomLocations","");
                places=SlayerLocations.catalog(minecraft);
                for(String[][] page:SLAYER_PAGES) for(String[] t:page)
                    UnsClient.STATS.setFlag("slayer."+t[0],!SLAYER_OFF_BY_DEFAULT.contains(t[0]));
                UnsClient.STATS.setOption("slayerHealThreshold",3);UnsClient.STATS.setOption("slayerColor",7);
            }
            case 21 -> {
                endTextEdit();
                UnsClient.STATS.setOption("dropDisplayMode",1);UnsClient.STATS.setOption("dropPriceSource",0);UnsClient.STATS.setFlag("dropTitleAnimation",true);UnsClient.STATS.setFlag("dropCardAnimation",true);DropAlerts.displayChanged();
                UnsClient.STATS.setOption("dropMinimumRarity",0);UnsClient.STATS.setTextOption("dropIgnoreItems","");
                UnsClient.STATS.setOption("dropDuration",1);UnsClient.STATS.setOption("dropSize",0);
                UnsClient.STATS.setFlag("dropSound",true);UnsClient.STATS.setFlag("dropCard",true);
            }
            case 22 -> UnsClient.STATS.setOption("cooldownHudColor",7);
            case 23 -> {
                EventAlerts.selectAll(true);
                UnsClient.STATS.setFlag("eventReminderAtStart",false);
                UnsClient.STATS.setFlag("eventReminder1Min",false);
                UnsClient.STATS.setFlag("eventReminder5Min",true);
                UnsClient.STATS.setFlag("eventReminder10Min",false);
                for(var warning:DonExpressoTimer.WARNINGS) UnsClient.STATS.setFlag(warning.setting(),true);
                UnsClient.STATS.setOption("eventCardDuration",1);
            }
            case 24 -> {
                UnsClient.STATS.setOption("forgeReminderDelay",1);UnsClient.STATS.setOption("forgeReminderAction",0);
                UnsClient.STATS.setFlag("forgeReminderBusy",false);
                UnsClient.STATS.setFlag("forgeReminderChat",true);UnsClient.STATS.setFlag("forgeReminderCards",true);
                UnsClient.STATS.setFlag("forgeCardAnimation",true);UnsClient.STATS.setFlag("forgeReminderResendLobby",true);
                UnsClient.STATS.setOption("forgeCardDuration",1);UnsClient.STATS.setOption("forgeCardDesign",0);
            }
            case 25 -> UnsClient.STATS.setOption("fireSaleCardDuration",1);
            case 27 -> {
                UnsClient.STATS.setHudScale(10,1f);
                for(int threshold:new int[]{75,50,25,10,5,0})
                    UnsClient.STATS.setFlag("fuelWarning"+threshold,true);
            }
            case 46 -> UnsClient.STATS.setOption("drillFuelItemDisplay",0);
            case 47 -> {
                endTextEdit();
                UnsClient.STATS.setTextOption("profitTrackerItems","ENCHANTED_MITHRIL");
                UnsClient.STATS.setFlag("profitTrackerBackground",true);
                UnsClient.STATS.setFlag("profitTrackerBazaar",true);
                ProfitTracker.reset();
            }
            case 31 -> {
                UnsClient.STATS.setTextOption("sackNotificationItems","Glossy Gemstone");
            }
            case 34 -> {
                endTextEdit();
                partyEditor=-1;
                PartyAssist.reset();
                dScroll=dTarget=0;
            }
            case 33 -> {
                UnsClient.STATS.setFlag("sackValue",true);
                UnsClient.STATS.setFlag("sackValueBazaar",false);
                UnsClient.STATS.setFlag("sackValueShortPrices",false);
                UnsClient.STATS.setFlag("sackValueHideZero",true);
            }
            case 32 -> {
                endTextEdit();
                UnsClient.STATS.setTextOption("completedCommissionText","COMMISSION COMPLETE!");
                UnsClient.STATS.setOption("completedCommissionColor",1);
                UnsClient.STATS.setOption("completedCommissionScale",0);
                UnsClient.STATS.setFlag("completedCommissionSound",false);
                UnsClient.STATS.setOption("completedCommissionSoundType",2);
            }
            case 39 -> UnsClient.STATS.setFlag("fishingTimerTextOnly",false);
            case 40 -> {UnsClient.STATS.setFlag("storageCustomNames",true);UnsClient.STATS.setFlag("storageContentPreview",true);}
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
    private void changeCommissionSound(int index) {
        int sound=Math.floorMod(index,AbilityReady.SOUNDS.length);
        UnsClient.STATS.setOption("completedCommissionSoundType",sound);
        AbilityReady.playSound(sound);
    }
    private void setFreelookKey(InputConstants.Key key) {
        UnsClient.freelookKey.setKey(key);KeyMapping.resetMapping();minecraft.options.save();freelookBinding=false;revision++;
    }
    private void setZoomKey(InputConstants.Key key) {
        UnsClient.zoomKey.setKey(key);
        KeyMapping.resetMapping();
        minecraft.options.save();
        zoomBinding=false;
        revision++;
    }
    private void setAutoKey(InputConstants.Key key) {
        UnsClient.autoClickKey.setKey(key);KeyMapping.resetMapping();minecraft.options.save();autoBinding=false;revision++;
    }
    private void setModuleKey(KeyMapping mapping,InputConstants.Key key) {
        mapping.setKey(key);CommandKeybinds.saveKey(mapping,key);KeyMapping.resetMapping();minecraft.options.save();moduleBinding=null;revision++;
    }
    private void setItemSearchKey(InputConstants.Key key) {
        UnsClient.itemSearchKey.setKey(key);KeyMapping.resetMapping();minecraft.options.save();itemSearchBinding=false;revision++;
    }
    private void beginTextEdit(String key,String fallback) {
        textEditingKey=key;textDraft=UnsClient.STATS.textOption(key,fallback);
        textEditing=true;textSelectAll=false;textCursor=textDraft.length();
        minecraft.onTextInputFocusChange(this,true);revision++;
    }
    private void endTextEdit() {
        if(textEditing) minecraft.onTextInputFocusChange(this,false);
        textEditing=false;textSelectAll=false;textEditingKey="";
    }
    private int textVisibleStart() {
        int start=Math.min(textCursor,textDraft.length());
        while(start>0) {
            int prev=textDraft.offsetByCodePoints(start,-1);
            if(ui.width(textDraft.substring(prev,Math.min(textCursor,textDraft.length())),13.5f,false)>textInner-6) break;
            start=prev;
        }
        return start;
    }
    private void insertText(String text) {
        if(textSelectAll) {textDraft="";textCursor=0;textSelectAll=false;}
        int room=Math.max(0,256-textDraft.length());
        if(room==0) return;
        if(text.length()>room) {
            int end=room;
            if(end>0 && end<text.length() && Character.isHighSurrogate(text.charAt(end-1))
                && Character.isLowSurrogate(text.charAt(end))) end--;
            text=text.substring(0,end);
        }
        textDraft=textDraft.substring(0,textCursor)+text+textDraft.substring(textCursor);
        textCursor+=text.length();
    }
    private void applyTextEdit() {
        if(textEditingKey.equals("playerGlowAdd")) {addGlowPlayer();return;}
        if(textEditingKey.equals("eventPickerSearch")) {eventQuery=textDraft.strip();eventOffset=0;endTextEdit();return;}
        if(textEditingKey.equals("locationSearch")) {endTextEdit();return;}
        if(textEditingKey.equals("profitTrackerSearch")) {
            profitItemQuery=textDraft.strip();profitItemOffset=0;endTextEdit();return;
        }
        if(textEditingKey.startsWith("partyRule.")) {
            PartyAssist.cancel();
        }
        if(textEditingKey.startsWith("dungeons.")) {dungeonNotice="";confirmRemove="";}
        UnsClient.STATS.setTextOption(textEditingKey,textDraft.strip());
        if(textEditingKey.startsWith("partyRule.") && partyEditor>=0 && !PartyAssist.rule(partyEditor).valid())
            UnsClient.STATS.setFlag(PartyAssist.key(partyEditor)+"enabled",false);
        endTextEdit();
    }

    // =====================================================================================
    // Input
    // =====================================================================================
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(moduleBinding!=null) {setModuleKey(moduleBinding,InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;}
        if(itemSearchBinding) {setItemSearchKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;}
        if(freelookBinding) {setFreelookKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;}
        if(zoomBinding) {setZoomKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));return true;}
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
        if(dialog==20 && dialogPage==LOCATION_PAGE && slayerLocationsExpanded && vertical!=0) {
            locationOffset=Math.clamp(locationOffset+(vertical>0?-4:4),0,locationMax);
            revision++;
            return true;
        }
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
        if(moduleBinding!=null) {
            if(event.key()==InputConstants.KEY_ESCAPE) moduleBinding=null;
            else {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setModuleKey(moduleBinding,key);
            }
            revision++;return true;
        }
        if(zoomBinding) {
            if(event.key()==InputConstants.KEY_ESCAPE) zoomBinding=false;
            else {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setZoomKey(key);
            }
            revision++;
            return true;
        }
        if(itemSearchBinding) {
            if(event.key()==InputConstants.KEY_ESCAPE) itemSearchBinding=false;
            else {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setItemSearchKey(key);
            }
            revision++;return true;
        }
        if(freelookBinding) {
            if(event.key()==InputConstants.KEY_ESCAPE) freelookBinding=false;
            else {
                var key=event.key()==InputConstants.KEY_BACKSPACE || event.key()==InputConstants.KEY_DELETE
                    ?InputConstants.UNKNOWN:InputConstants.getKey(event);
                if(key==InputConstants.UNKNOWN || !minecraft.options.keyFullscreen.matches(key)) setFreelookKey(key);
            }
            revision++;return true;
        }
        if(textEditing) {
            revision++;
            if(event.key()==InputConstants.KEY_ESCAPE) {endTextEdit();return true;}
            if(event.key()==InputConstants.KEY_RETURN) {applyTextEdit();UnsClient.STATS.save();return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_A) {textSelectAll=true;return true;}
            if(event.hasControlDown() && event.key()==InputConstants.KEY_C) {
                if(textSelectAll) minecraft.keyboardHandler.setClipboard(textDraft);return true;
            }
            if(event.hasControlDown() && event.key()==InputConstants.KEY_V) {
                insertText(minecraft.keyboardHandler.getClipboard().replaceAll("[\\p{Cntrl}]",""));return true;
            }
            int key=event.key();
            if(key==InputConstants.KEY_LEFT || key==InputConstants.KEY_RIGHT || key==InputConstants.KEY_HOME || key==InputConstants.KEY_END) {
                if(key==InputConstants.KEY_HOME) textCursor=0;
                else if(key==InputConstants.KEY_END) textCursor=textDraft.length();
                else if(key==InputConstants.KEY_LEFT) textCursor=textSelectAll?0:textCursor>0?textDraft.offsetByCodePoints(textCursor,-1):0;
                else textCursor=textSelectAll?textDraft.length():
                    textCursor<textDraft.length()?textDraft.offsetByCodePoints(textCursor,1):textDraft.length();
                textSelectAll=false;return true;
            }
            if(key==InputConstants.KEY_BACKSPACE || key==InputConstants.KEY_DELETE) {
                if(textSelectAll) {textDraft="";textCursor=0;textSelectAll=false;}
                else if(key==InputConstants.KEY_BACKSPACE && textCursor>0) {
                    int prev=textDraft.offsetByCodePoints(textCursor,-1);
                    textDraft=textDraft.substring(0,prev)+textDraft.substring(textCursor);textCursor=prev;
                } else if(key==InputConstants.KEY_DELETE && textCursor<textDraft.length()) {
                    int next=textDraft.offsetByCodePoints(textCursor,1);
                    textDraft=textDraft.substring(0,textCursor)+textDraft.substring(next);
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
        if(textEditing && !Character.isISOControl(event.codepoint())) {
            insertText(event.codepointAsString());revision++;return true;
        }
        if(searchFocus && query.length()<80 && !Character.isISOControl(event.codepoint())) {
            if(selectAll) query="";
            selectAll=false;query+=event.codepointAsString();scroll=0;targetScroll=0;revision++;return true;
        }
        return super.charTyped(event);
    }
    @Override public void removed() {
        endTextEdit();focusSearch(false);surface.close();lastSignature="";lastDraw=0;super.removed();
    }
}
