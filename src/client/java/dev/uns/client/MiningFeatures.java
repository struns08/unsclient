package dev.uns.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.regex.Pattern;

/** Client-only mining aids. All inputs come from messages and world data already received. */
public final class MiningFeatures {
    private record Point(String name,int x,int y,int z) {}
    private static final List<Point> EMISSARIES=List.of(
        new Point("Lava Springs",58,198,-8),new Point("Cliffside Veins",42,134,22),
        new Point("Rampart's Quarry",-72,153,-10),new Point("Upper Mines",-132,174,-50),
        new Point("Royal Mines",171,150,31),new Point("Dwarven Village",-37,200,-131),
        new Point("Dwarven Mines",89,198,-92));
    private static final Map<String,String> CLUES=Map.ofEntries(
        Map.entry("yellow and see through","Yellow Stained Glass"),
        Map.entry("circular and sometimes moves","Compass"),
        Map.entry("expensive minerals","Mithril"),
        Map.entry("useful during celebrations","Firework Rocket"),
        Map.entry("hot and gives energy","Coffee (Cheap, Decent or Black)"),
        Map.entry("tall and can be opened","Wooden Door or Iron Door"),
        Map.entry("brown and fluffy","Rabbit Foot"),
        Map.entry("explosive but more than usual","Superboom TNT"),
        Map.entry("wearable and grows","Pumpkin"),
        Map.entry("shiny and makes sparks","Flint and Steel"),
        Map.entry("green and some dudes trade stuff for it","Emerald"),
        Map.entry("red and soft","Red Wool"));
    private static final Pattern FETCH=Pattern.compile("^\\[NPC] Fetchur: (?:it['’]?s|they['’]?re) (.+?)[.!?]*$",Pattern.CASE_INSENSITIVE);
    private static final Pattern PUZZLE=Pattern.compile("^\\[NPC] Puzzler: ([▲▶◀▼]{10})$");
    private static final Pattern COMM=Pattern.compile("^\\s*(.+?):\\s*(DONE|[0-9]+(?:\\.[0-9]+)?%)\\s*$");
    private static final Pattern POWDER=Pattern.compile("(Mithril|Gemstone|Glacite):\\s*([\\d,]+)");
    private static final Set<String> HOLLOWS=Set.of("Crystal Hollows","Crystal Nucleus","Jungle","Jungle Temple",
        "Mithril Deposits","Goblin Holdout","Precursor Remnants","Magma Fields","Mines of Divan",
        "Fairy Grotto","Lost Precursor City","Goblin Queen's Den","Khazad-dûm","Khazad-dum","Bal");
    private static Point puzzler;
    private static long puzzlerExpires;
    private static boolean puzzlerHadBlock;
    private static net.minecraft.client.multiplayer.ClientLevel puzzlerWorld;
    public static void blockBroken(BlockPos pos) {
        if(puzzler!=null && pos.getX()==puzzler.x && pos.getY()==puzzler.y && pos.getZ()==puzzler.z)
            puzzler=null;
    }
    private static List<String> commissions=List.of();
    private static final Map<String,Long> announced=new HashMap<>();
    private static long commissionCompleteUntil;
    private static Map<String,String> powders=Map.of();
    private static final Map<String,Long> powderDiff=new HashMap<>();
    private static final Map<String,Long> powderChanged=new HashMap<>();
    private static List<String> lastTab=List.of();
    private static final Panel COMM_PANEL=new Panel("commission_hud");
    private static final Panel POWDER_PANEL=new Panel("powder_hud");
    private static final Panel MAP_PANEL=new Panel("hollows_map");
    private static final Panel[] PREVIEW={new Panel("preview_commissions"),new Panel("preview_powder"),new Panel("preview_hollows")};
    private static final HollowsMap MAP=new HollowsMap();
    static Map<HollowsMap.Place,BlockPos> crystalSpots() { return MAP.localSnapshot(); }
    static void sharedSpot(HollowsMap.Place place,BlockPos pos) { MAP.addShared(place,pos); }

    static void chat(String raw) {
        Minecraft client=Minecraft.getInstance();
        if(UnsClient.STATS.extra(5) && inHollows(client)) MAP.chat(client,raw);
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return;
        String line=raw.replaceAll("§.","").strip();
        var fetch=FETCH.matcher(line);
        if(UnsClient.STATS.extra(1) && fetch.matches()) {
            String answer=CLUES.get(fetch.group(1).toLowerCase(Locale.ROOT));
            if(answer!=null) {
                if(UnsClient.STATS.flag("fetchurNotification",false))
                    NotificationHud.show("FETCHUR",answer,net.minecraft.world.item.ItemStack.EMPTY,
                        (UnsClient.STATS.option("fetchurCardDuration",1,3)+2)*1000);
                else client.player.sendSystemMessage(ChatMessages.message("Fetchur: "+answer));
            }
        }
    }

    /** Read the original server message before chat filters can suppress it. */
    public static void puzzlerChat(String raw) {
        var client=Minecraft.getInstance();
        if(client.player==null || client.level==null || !SkyblockContext.onSkyblock(client)
            || !UnsClient.STATS.extra(2)) return;
        String line=raw.replaceAll("§.","").strip();
        var puzzle=PUZZLE.matcher(line);
        if(UnsClient.STATS.extra(2) && puzzle.matches()) {
            int x=181,z=135;
            for(char arrow:puzzle.group(1).toCharArray()) {
                switch(arrow) { case '▲' -> z++; case '▼' -> z--; case '◀' -> x++; case '▶' -> x--; }
            }
            puzzler=new Point("Puzzler chest",x,195,z);
            puzzlerWorld=client.level;
            puzzlerHadBlock=false;
            puzzlerExpires=System.currentTimeMillis()+120_000;
            if(UnsClient.STATS.flag("puzzlerNotification",false))
                NotificationHud.show("PUZZLER",x+", 195, "+z,net.minecraft.world.item.ItemStack.EMPTY,
                    (UnsClient.STATS.option("puzzlerCardDuration",1,3)+2)*1000);
            else client.player.sendSystemMessage(ChatMessages.message("Puzzler: "+x+", 195, "+z));
        }
    }
    static void commissionCompleted(String name) {
        commissionCompleteUntil=System.currentTimeMillis()+120_000;
        // A menu can tell us there is a reward without identifying the completed task.
        if(name==null) return;
        String key=commissionKey(name);
        long matches=commissions.stream().filter(row->commissionKey(rowName(row)).equals(key)).count();
        if(matches==1) announced.put(key,System.currentTimeMillis()+4_000);
    }
    private static String rowName(String row) { return row.substring(0,row.lastIndexOf(": ")); }
    private static String commissionKey(String name) {
        return name.strip().replace('’','\'').toLowerCase(Locale.ROOT);
    }
    static boolean awaitingTab(String name) {
        return !announced.isEmpty() && announced.getOrDefault(commissionKey(name),0L)>System.currentTimeMillis();
    }
    static void commissionClaimed() { commissionCompleteUntil=0; announced.clear(); }
    static boolean commissionPending() { return System.currentTimeMillis()<commissionCompleteUntil; }
    private static List<String> tabLines(Minecraft client) {
        return SkyblockContext.tabLines(client);
    }
    static void tick(Minecraft client) {
        if(!SkyblockContext.onSkyblock(client) || client.player==null) { reset(); return; }
        if(puzzlerWorld!=client.level) puzzler=null;
        if(!UnsClient.STATS.extra(2)) puzzler=null;
        if(puzzler!=null) {
            var pos=new BlockPos(puzzler.x,puzzler.y,puzzler.z);
            if(System.currentTimeMillis()>=puzzlerExpires) puzzler=null;
            else if(client.level!=null && client.level.hasChunkAt(pos)) {
                boolean air=client.level.getBlockState(pos).isAir();
                if(air && puzzlerHadBlock) puzzler=null;
                else if(!air) puzzlerHadBlock=true;
            }
        }
        List<String> lines=tabLines(client);
        if(!lines.equals(lastTab)) {
            lastTab=lines;
            List<String> comm=new ArrayList<>();
            Map<String,String> powder=new LinkedHashMap<>();
            boolean inComms=false;
            for(String line:lines) {
                if(line.startsWith("Commissions")) {inComms=true;continue;}
                if(inComms && !line.startsWith(" ")) inComms=false;
                var c=COMM.matcher(line);
                if(inComms && c.matches() && comm.size()<5) comm.add(c.group(1).strip()+": "+c.group(2));
                var p=POWDER.matcher(line);
                if(p.find()) powder.put(p.group(1),p.group(2));
            }
            // Keep each server row intact and in slot order, including on a claim.
            announced.keySet().removeIf(key->comm.stream().noneMatch(row->
                commissionKey(rowName(row)).equals(key) && !row.endsWith(": DONE")));
            boolean hadDone=commissions.stream().anyMatch(s->s.endsWith(": DONE"));
            boolean hasDone=comm.stream().anyMatch(s->s.endsWith(": DONE"));
            if(commissionPending() && hadDone && !hasDone) commissionClaimed();
            for(var entry:powder.entrySet()) {
                String old=powders.get(entry.getKey());
                if(old!=null && !old.equals(entry.getValue())) try {
                    long diff=Long.parseLong(entry.getValue().replace(",",""))-Long.parseLong(old.replace(",",""));
                    powderDiff.put(entry.getKey(),diff);powderChanged.put(entry.getKey(),System.currentTimeMillis());
                } catch(NumberFormatException ignored) {}
            }
            commissions=List.copyOf(comm); powders=Map.copyOf(powder);
        }
        if(UnsClient.STATS.extra(5) && inHollows(client)) MAP.tick(client);
        else MAP.reset();
    }
    static boolean inHollows(Minecraft client) {
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return false;
        if(client.player.getX()<202 || client.player.getX()>823 || client.player.getZ()<202 || client.player.getZ()>823) return false;
        String area=SkyblockContext.area(client);
        if(HOLLOWS.contains(area) || HollowsMap.Place.named(area)!=null || CrystalSharing.inHollowsLobby()) return true;
        for(String line:lastTab) if(line.strip().equals("Area: Crystal Hollows") || line.strip().equals("Crystal Hollows")) return true;
        return false;
    }
    private static void reset() {
        puzzler=null;puzzlerWorld=null;commissions=List.of();commissionClaimed();powders=Map.of();powderDiff.clear();powderChanged.clear();lastTab=List.of();MAP.reset();
    }
    private static String powderValue(String name) {
        String value=powders.get(name);
        long diff=powderDiff.getOrDefault(name,0L);
        if(diff!=0 && System.currentTimeMillis()-powderChanged.getOrDefault(name,0L)<2000)
            return value+" ("+(diff>0?"+":"")+String.format(Locale.ROOT,"%,d",diff)+")";
        return value;
    }
    static void render(GuiGraphicsExtractor graphics,DeltaTracker delta) {
        Minecraft client=Minecraft.getInstance();
        if(client.player==null || client.gui.screen()!=null || !SkyblockContext.onSkyblock(client)) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        boolean completed=commissions.stream().anyMatch(s->s.endsWith(": DONE"))
            || commissionPending();
        if(UnsClient.STATS.extra(0) && CommissionMarkers.inDwarven(client)
            && (!UnsClient.STATS.emissariesOnlyDone() || completed)) {
            int emissaryColor=VisualFeatures.color(UnsClient.STATS.option(
                "emissaryMarkerColor",7,VisualFeatures.PALETTE.length));
            if(UnsClient.STATS.flag("emissaryClosest",false)) {
                Point closest=null;double best=Double.MAX_VALUE;
                for(Point point:EMISSARIES) {
                    double dx=point.x-client.player.getX(),dy=point.y-client.player.getY(),dz=point.z-client.player.getZ();
                    double distance=dx*dx+dy*dy+dz*dz;
                    if(distance<best) {best=distance;closest=point;}
                }
                if(closest!=null) waypoint(graphics,closest,"Emissary · "+closest.name,emissaryColor,WaypointStyle.showBox());
            } else for(Point point:EMISSARIES)
                waypoint(graphics,point,"Emissary · "+point.name,emissaryColor,WaypointStyle.showBox());
        }
        if(UnsClient.STATS.extra(2) && puzzler!=null) {
            waypoint(graphics,puzzler,puzzler.name,Ui.ACCENT);
            drawPuzzleBlock(graphics,puzzler);
        }
        int[] occupied=new int[4];
        if(UnsClient.STATS.extra(3) && !commissions.isEmpty()) {
            String[] names=new String[commissions.size()],values=new String[names.length];
            for(int i=0;i<names.length;i++) {
                String line=commissions.get(i); int split=line.lastIndexOf(": ");
                names[i]=line.substring(0,split); values[i]=awaitingTab(names[i])?"DONE":line.substring(split+2);
            }
            COMM_PANEL.rows(graphics,0,"Commissions",names,values,UnsClient.STATS.hudAnchor(0),occupied);
        }
        if(UnsClient.STATS.extra(4) && !powders.isEmpty()) {
            String[] names=List.of("Mithril","Gemstone","Glacite").stream().filter(powders::containsKey).toArray(String[]::new);
            String[] values=Arrays.stream(names).map(MiningFeatures::powderValue).toArray(String[]::new);
            POWDER_PANEL.rows(graphics,1,"Powders",names,values,UnsClient.STATS.hudAnchor(1),occupied);
        }
        if(UnsClient.STATS.extra(5) && inHollows(client)) {
            MAP.drawWaypoints(graphics);
            MAP_PANEL.prepareMap();
            MAP_PANEL.place(graphics,2,UnsClient.STATS.hudAnchor(2),occupied);
        }
    }

    private static void drawPuzzleBlock(GuiGraphicsExtractor g,Point block) {
        var client=Minecraft.getInstance();
        var camera=client.gameRenderer.mainCamera();
        var eye=camera.position();
        var projection=camera.getViewRotationProjectionMatrix(new org.joml.Matrix4f());
        float[] xs=new float[8],ys=new float[8];
        for(int i=0;i<8;i++) {
            var v=new org.joml.Vector4f((float)(block.x+(i&1)-eye.x),
                (float)(block.y+((i>>1)&1)-eye.y),(float)(block.z+((i>>2)&1)-eye.z),1).mul(projection);
            if(v.w<=0) return;
            xs[i]=(v.x/v.w+1)*g.guiWidth()/2;
            ys[i]=(1-v.y/v.w)*g.guiHeight()/2;
        }
        for(int i=0;i<8;i++) for(int bit:new int[]{1,2,4}) if((i&bit)==0) {
            int j=i|bit;
            float dx=xs[j]-xs[i],dy=ys[j]-ys[i];
            float length=(float)Math.hypot(dx,dy);
            if(length>5000) continue;
            var pose=g.pose();pose.pushMatrix();pose.translate(xs[i],ys[i]);
            pose.rotate((float)Math.atan2(dy,dx));
            g.fill(0,-1,Math.round(length),1,Ui.ACCENT);pose.popMatrix();
        }
    }
    private static void waypoint(GuiGraphicsExtractor g,Point p,String name,int color) {
        CommissionMarkers.drawWaypoint(g,name,p.x,p.y,p.z,color);
    }
    private static void waypoint(GuiGraphicsExtractor g,Point p,String name,int color,boolean boxed) {
        CommissionMarkers.drawWaypoint(g,name,p.x,p.y,p.z,color,boxed);
    }
    static Panel previewPanel(int index) {
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        Panel panel=PREVIEW[index];
        if(index==0) {
            String[] names,values;
            if(commissions.isEmpty()) {
                names=new String[]{"Mithril Miner","Goblin Slayer","Royal Mines"};
                values=new String[]{"45%","80%","DONE"};
            } else {
                names=new String[commissions.size()];values=new String[names.length];
                for(int i=0;i<names.length;i++) {
                    String line=commissions.get(i);int split=line.lastIndexOf(": ");
                    names[i]=line.substring(0,split);values[i]=line.substring(split+2);
                }
            }
            panel.prepareRows(0,"Commissions",names,values);
        } else if(index==1) {
            String[] names=powders.isEmpty()?new String[]{"Mithril","Gemstone","Glacite"}:
                List.of("Mithril","Gemstone","Glacite").stream().filter(powders::containsKey).toArray(String[]::new);
            String[] values=powders.isEmpty()?new String[]{"120,000","85,000","12,000"}:
                Arrays.stream(names).map(powders::get).toArray(String[]::new);
            panel.prepareRows(1,"Powder",names,values);
        } else panel.prepareMap();
        return panel;
    }
    static void closePreviews() { for(Panel panel:PREVIEW) panel.close(); }

    /** Cache the panel artwork separately from the selected HUD font. */
    static final class Panel {
        private static final int TEXTURE_DENSITY=4;
        private static final int FIRST_ROW=26;
        private final DashboardTexture texture;
        private final SmoothCanvas canvas=new SmoothCanvas();
        private String signature="";
        private int width,height,accent,rowHeight,labelX;
        private Component heading;
        private Component[] labels,amounts;
        private int[] amountColors;
        private boolean mapPanel;
        private int hudModule;
        Panel(String id) { texture=new DashboardTexture(id); }
        int width() { return width; }
        int height() { return height; }
        void close() { texture.close();signature="";width=height=0; }
        void begin(int w,int h,String icon) {
            width=w;height=h;texture.resize(w*TEXTURE_DENSITY,h*TEXTURE_DENSITY);
            canvas.begin(texture.pixels(),w*TEXTURE_DENSITY,h*TEXTURE_DENSITY,TEXTURE_DENSITY);
            HudStyle.panel(canvas,w,h,accent,icon);
        }
        void finish() { canvas.end();texture.upload(); }
        void drawAt(GuiGraphicsExtractor g,HudLayout.Bounds b) {
            HudStyle.use(hudModule);
            texture.draw(g,b.x(),b.y(),b.width(),b.height());
            var pose=g.pose();
            pose.pushMatrix();
            pose.translate(b.x(),b.y());
            pose.scale(b.width()/(float)width,b.height()/(float)height);
            HudFont.draw(g,Minecraft.getInstance().font,heading,HudStyle.TITLE_X,9,accent,false);
            if(!mapPanel) {
                var font=Minecraft.getInstance().font;
                for(int i=0;i<labels.length;i++) {
                    int y=FIRST_ROW+i*rowHeight+4;
                    HudFont.draw(g,font,labels[i],labelX,y,HudStyle.LABEL,false);
                    HudFont.draw(g,font,amounts[i],width-10-font.width(amounts[i]),y,amountColors[i],false);
                }
            }
            pose.popMatrix();
            if(mapPanel) MAP.draw(g,b);
        }
        void prepareMap() {
            hudModule=8;HudStyle.use(hudModule);
            String mapKey="regional-map|"+Ui.ACCENT+"|"+HudFont.selection()+"|"+HudStyle.design();
            if(mapKey.equals(signature)) return;
            mapPanel=true;
            accent=Ui.ACCENT;
            heading=HudFont.bold("CRYSTAL HOLLOWS");
            begin(174,194,"map");
            finish();signature=mapKey;
        }
        void rows(GuiGraphicsExtractor g,int kind,String title,String[] names,String[] values,int anchor,int[] occupied) {
            prepareRows(kind,title,names,values);
            place(g,kind,anchor,occupied);
        }
        void prepareRows(int kind,String title,String[] names,String[] values) {
            hudModule=kind==0?6:7;HudStyle.use(hudModule);
            int colorIndex=UnsClient.STATS.option(kind==0?"commissionHudColor":"powderHudColor",7,
                VisualFeatures.PALETTE.length);
            accent=VisualFeatures.color(colorIndex);
            String key=title+Arrays.toString(names)+Arrays.toString(values)+"|"+accent+"|"+HudFont.selection()+"|"+HudStyle.design();
            if(key.equals(signature)) return;
            mapPanel=false;
            var font=Minecraft.getInstance().font;
            heading=HudFont.bold(kind==0?"COMMISSIONS":"POWDER");
            labels=new Component[names.length];
            amounts=new Component[values.length];
            amountColors=new int[values.length];
            rowHeight=kind==0?21:17;
            labelX=kind==0?10:21;
            int w=164;
            for(int i=0;i<values.length;i++) {
                amounts[i]=HudFont.bold(values[i]);
                amountColors[i]=values[i].equals("DONE")?Ui.OK:accent;
                w=Math.max(w,Math.min(320,font.width(HudFont.text(names[i]))+font.width(amounts[i])+labelX+22));
            }
            begin(w,FIRST_ROW+names.length*rowHeight+5,kind==0?"flag":"gem");
            for(int i=0;i<names.length;i++) {
                labels[i]=HudFont.fit(names[i],w-labelX-22-font.width(amounts[i]));
                int y=FIRST_ROW+i*rowHeight;
                if(kind==0) {
                    float progress=values[i].equals("DONE")?1f:Float.parseFloat(values[i].replace("%",""))/100f;
                    HudStyle.meter(canvas,10,y+15,w-20,2.5f,progress,amountColors[i]);
                } else {
                    int hue=switch(names[i]) {
                        case "Mithril" -> 0xff63dfb7;
                        case "Gemstone" -> 0xffff8be1;
                        default -> 0xff88cbff;
                    };
                    canvas.round(9,y+4.5f,7,7,2,Ui.alpha(hue,.23f));
                    canvas.round(10.5f,y+6,4,4,1,hue);
                }
            }
            finish();signature=key;
        }
        void place(GuiGraphicsExtractor g,int kind,int anchor,int[] occupied) {
            if(kind<3) {
                drawAt(g,HudLayout.bounds(kind,g.guiWidth(),g.guiHeight(),width,height));
                return;
            }
        }
    }
}

