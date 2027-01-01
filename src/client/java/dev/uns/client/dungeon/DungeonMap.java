package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;
import dev.uns.client.UnsClient;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.*;

final class DungeonMap {
    static DungeonLayout layout;
    private static MapItemSavedData data;
    private static MapId mapId;
    private static int left,top,size;
    private static boolean calibrated;
    private static String configuredFloor;
    private static final Map<String,Marker> players=new LinkedHashMap<>();
    private record Marker(String name,int x,int y,boolean self,boolean identified) {}
    private static int playersUpdated=-100;
    static List<LeapMenuRules.Target> leapTargets() {
        if(ticks-playersUpdated>10 || isInBoss()) return List.of();
        return players.values().stream().map(p->new LeapMenuRules.Target(p.name,p.x,p.y,!p.self&&p.identified)).toList();
    }
    static void drawLeap(GuiGraphicsExtractor g) {
        draw(g,false,-1);
    }
    static void drawLargeLeap(GuiGraphicsExtractor g) {draw(g,false,12);}
    static int leapRoom(double mx,double my) {
        if(layout==null || isInBoss())return -1;
        for(var c:layout.cells) {
            int x=px(c.col)-size/2,y=pz(c.row)-size/2;
            if(mx>=x&&mx<x+size&&my>=y&&my<y+size) {
                var root=c.leader==null?c:c.leader;return root.row*6+root.col;
            }
        }
        return -1;
    }
    static String leapRoomTarget(List<LeapMenuRules.Target> targets,double x,double y) {
        return LeapMenuRules.onlyInRoom(targets,leapRoom(x,y),t->leapRoom(t.x(),t.y()));
    }
    private static final int[] COLORS={0,0xff000000,0xffffffff,0xff53cbb7,0xffffbe56,0xffef5350,0xff55e778,0xff64ceff,0xffbb81ff,0xffff90c6};

    static boolean enabled() {
        return on("dungeonMap.enableMap") || on("leapOverlay.showMap") || on("logDungeons")
            || group(PARTY_STATS) || group(ROOM_EDITOR) || on("scanMimic") || on("doorHighlight.enableDoorHighlight")
            || on("dungeonInfo") || on("scanInfo") || on("logDungeonChatInfo");
    }
    static boolean available() {return layout!=null && (data!=null || layout.hasRooms());}
    static void enter() {
        layout=new DungeonLayout();
        configure(floor);
        DungeonHistory.enter();
    }
    static void reset() {
        layout=null;data=null;mapId=null;calibrated=false;configuredFloor=null;
        players.clear();DungeonHistory.reset();DungeonDoors.reset();
        playersUpdated=-100;
    }
    // Use floor dimensions until the first server map calibrates the exact margins.
    static void configure(String id) {
        configuredFloor=id;
        int f=id.equals("E")?0:id.length()==2?Character.digit(id.charAt(1),10):7;
        size=f<=3?18:16;
        left=f<2?22:f<=3?11:5;
        top=f==0?22:f<=3?11:f==4?16:5;
    }
    static boolean inside(DungeonLayout.Cell c) {
        return px(c.col)+size/2<=128 && pz(c.row)+size/2<=128;
    }
    static int px(int col) {return left+col*(size+4)+size/2;}
    static int pz(int row) {return top+row*(size+4)+size/2;}
    private static int x(double v) {return px(0)+(int)Math.round((v-DungeonLayout.FIRST-.5)*(size+4)/32);}
    private static int z(double v) {return pz(0)+(int)Math.round((v-DungeonLayout.FIRST-.5)*(size+4)/32);}
    private static int pixel(int x,int y) {return x>=0 && y>=0 && x<128 && y<128 && data!=null?data.colors[x+y*128]&255:0;}
    static boolean calibrate(byte[] colors) {
        for(int i=0;i<colors.length;i++) {
            if(colors[i]!=30 || i%128!=0 && colors[i-1]==30 || i>=128 && colors[i-128]==30) continue;
            int n=1;
            while(i+n<colors.length && (i+n)%128!=0 && colors[i+n]==30) n++;
            if(n!=16 && n!=18 || i+(n-1)*128>=colors.length || colors[i+(n-1)*128]!=30) continue;
            size=n;
            left=i%128%(n+4);top=i/128%(n+4);
            if(left==0) left=n+4;
            if(top==0) top=n+4;
            return true;
        }
        return false;
    }
    private static void readMap(Minecraft mc) {
        for(int i=8;i>=0;i--) {
            var id=mc.player.getInventory().getItem(i).get(DataComponents.MAP_ID);
            if(id==null) continue;
            var map=mc.level.getMapData(id);
            if(map==null) continue;
            if(!id.equals(mapId)) calibrated=false;
            data=map;mapId=id;break;
        }
        if(data==null) return;
        if(!calibrated) calibrated=calibrate(data.colors);
        if(!calibrated) return;
        readColors();
    }
    private static void readColors() {
        for(var c:layout.cells) {
            int x=px(c.col),z=pz(c.row);
            if(x+size/2>128 || z+size/2>128) continue;
            // Query the base color away from the checkmark. Grey means unexplored.
            int base=pixel(x-size/2,z-size/2),center=pixel(x,z);
            c.server(base,center==base?pixel(x-1,z+1):center);
            int east=pixel(x+size/2+2,z),south=pixel(x,z+size/2+2);
            int edgeX=pixel(x+size/2+2,z-size/2),edgeZ=pixel(x-size/2,z+size/2+2);
            if(base==63 && edgeX==63) {c.eastLink=true;c.eastDoor=0;}
            if(base==63 && edgeZ==63) {c.southLink=true;c.southDoor=0;}
            if(east!=0 && east!=85 && edgeX==0) c.eastDoor=east;
            if(south!=0 && south!=85 && edgeZ==0) c.southDoor=south;
            c.eastLocked|=c.eastDoor==119;c.southLocked|=c.southDoor==119;
        }
    }
    static void update(Minecraft mc) {
        if(layout==null || !enabled()) return;
        if(!calibrated && !floor.equals(configuredFloor)) configure(floor);
        if(!isInBoss() && !DungeonRun.finished) {
            layout.scan(mc.level,ticks);
            if(ticks%5==1 || data==null) readMap(mc);
            updatePlayers(mc);
            layout.refresh();
            if(ticks%5==1) DungeonDoors.update(mc,layout);
        }
        DungeonHistory.tick(layout);
    }
    private static void player(String name,BlockPos pos,double wx,double wz,boolean self) {
        int px=x(wx),py=z(wz);
        if(px<1 || px>=127 || py<1 || py>=127) return;
        players.put(name,new Marker(name,px,py,self,true));
        layout.visit(pos);
        DungeonHistory.position(name,pos);
    }
    private static void updatePlayers(Minecraft mc) {
        players.clear();
        playersUpdated=ticks;
        String own=mc.player.getGameProfile().name();
        player(own,mc.player.blockPosition(),mc.player.getX(),mc.player.getZ(),true);
        var icons=new ArrayList<MapDecoration>();
        if(data!=null && calibrated) for(var d:data.getDecorations())
            if(!d.type().equals(MapDecorationTypes.FRAME)) icons.add(d);
        var order=LeapMenuRules.orderedNames(API.getTeammates().stream()
            .map(p->new LeapMenuRules.Member(p.getName(),p.getIndex(),p.getDead())).toList(),own,icons.size());
        // Same tab/decorations association as Skyblocker's DungeonMap. Reject incomplete
        // snapshots, and cross-check loaded players so deaths/reorders cannot silently shift names.
        boolean aligned=!order.isEmpty();
        for(int i=0;i<order.size();i++) {
            String n=order.get(i);var mate=API.getTeammates().stream().filter(p->p.getName().equals(n)).findFirst().orElse(null);
            var entity=mate==null?null:mate.getRealPlayer();
            if(entity!=null && (Math.abs(x(entity.getX())-((icons.get(i).x()>>1)+64))>8
                ||Math.abs(z(entity.getZ())-((icons.get(i).y()>>1)+64))>8))aligned=false;
        }
        for(var mate:API.getTeammates()) {
            String name=mate.getName();
            if(mate.getDead() || name.equals(own)) continue;
            var entity=mate.getRealPlayer();
            if(entity!=null) player(name,entity.blockPosition(),entity.getX(),entity.getZ(),false);
            else {
                var named=icons.stream().filter(d->d.name().map(c->clean(c.getString()).strip().equals(name)).orElse(false)).findFirst();
                int icon=aligned?order.indexOf(name):-1;
                var d=named.orElse(icon>=0?icons.get(icon):null);
                if(d==null)continue;
                int dx=(d.x()>>1)+64,dz=(d.y()>>1)+64;
                if(dx>0 && dx<127 && dz>0 && dz<127) {
                    int col=Math.round((dx-px(0))/(float)(size+4)),row=Math.round((dz-pz(0))/(float)(size+4));
                    var tile=layout.cell(col,row);
                    if(tile!=null) {
                        players.put(name,new Marker(name,dx,dz,false,true));
                        tile.visited=true;DungeonHistory.position(name,tile.center);
                    }
                }
            }
        }
    }
    static int tint(String key,int fallback) {
        int i=number(key,0,COLORS.length);
        return i==0?fallback:COLORS[i];
    }
    static int background(String key,int fallback) {
        return (tint(key,fallback)&0xffffff) | (number(key+"Alpha",70,101)*255/100<<24);
    }
    private static int roomColor(DungeonLayout.Cell c) {
        int rgb=MapColor.getColorFromPackedId(c.color());
        if(c.color()==62) rgb=tint("trapColor",rgb);
        if(c.mimic && on("showMimic") && !DungeonRun.stats.mimic) rgb=tint("mimicColor",0xffbf3841);
        return c.tint(rgb);
    }
    private static int doorColor(int code) {
        return code==119?tint("witherColor",0xff27242c):MapColor.getColorFromPackedId(code);
    }
    private static void rooms(GuiGraphicsExtractor g,boolean vanilla) {
        for(var c:layout.cells) {
            if(!c.known() && !c.silhouette) continue;
            int x=px(c.col)-size/2,y=pz(c.row)-size/2;
            if(x<0 || y<0 || x+size>128 || y+size>128) continue;
            int color=c.known()?roomColor(c):MapColor.getColorFromPackedId(85);
            if(!vanilla || c.serverColor==0) g.fill(x,y,x+size,y+size,color);
            boolean east=c.joins(layout.cell(c.col+1,c.row)),south=c.joins(layout.cell(c.col,c.row+1));
            if(east) g.fill(x+size,y,x+size+4,y+size,color);
            else if(c.eastDoor!=0) g.fill(x+size,y+size/2-3,x+size+4,y+size/2+3,doorColor(c.eastDoor));
            if(south) g.fill(x,y+size,x+size,y+size+4,color);
            else if(c.southDoor!=0) g.fill(x+size/2-3,y+size,x+size/2+3,y+size+4,doorColor(c.southDoor));
            if(east && south && layout.cell(c.col+1,c.row).joins(layout.cell(c.col+1,c.row+1)))
                g.fill(x+size,y+size,x+size+4,y+size+4,color);
        }
    }
    private static void border(GuiGraphicsExtractor g) {
        if(!on("dungeonMap.showOutline")) return;
        int w=1+number("borderWidth",0,5);
        if(number("borderStyle",0,2)==0) {
            int color=tint("borderColor",0xff788299);
            g.fill(-w,-w,128+w,0,color);g.fill(-w,128,128+w,128+w,color);
            g.fill(-w,0,0,128,color);g.fill(128,0,128+w,128,color);
        } else {
            float phase=System.currentTimeMillis()%(60000L)/60000f*(1+number("borderSpeed",5,24));
            for(int i=0;i<128;i+=4) {
                float h=phase+i/512f;
                g.fill(i,-w,i+4,0,java.awt.Color.HSBtoRGB(h,.7f,1));
                g.fill(128,i,128+w,i+4,java.awt.Color.HSBtoRGB(h+.25f,.7f,1));
                g.fill(124-i,128,128-i,128+w,java.awt.Color.HSBtoRGB(h+.5f,.7f,1));
                g.fill(-w,124-i,0,128-i,java.awt.Color.HSBtoRGB(h+.75f,.7f,1));
            }
        }
    }
    static void draw(GuiGraphicsExtractor g,boolean preview) {
        draw(g,preview,0);
    }
    private static void draw(GuiGraphicsExtractor g,boolean preview,int leapHeads) {
        var mc=Minecraft.getInstance();
        border(g);
        g.fill(0,0,128,128,background("mapBackground",0xff111620));
        if(on("dungeonMap.backgroundBlur")) g.fill(0,0,128,128,0x66000000);
        if(preview) {
            for(int i=0;i<5;i++) for(int k=0;k<5;k++) {
                int x=10+22*i,y=10+22*k;
                g.fill(x,y,x+18,y+18,i+k==7?0xff883d49:i==k?0xff28795a:i<2?0xff553d2d:0xff795840);
            }
            g.centeredText(mc.font,Component.literal("Dungeon map"),64,60,-1);return;
        }
        if(!available()) return;
        boolean peek=UnsClient.peekRoomsKey!=null && UnsClient.peekRoomsKey.isDown();
        boolean vanilla=!peek && !on("dungeonMap.fancyMap") && data!=null;
        if(vanilla) {
            var state=new MapRenderState();
            mc.getMapRenderer().extractRenderState(mapId,data,state);g.map(state);
        }
        rooms(g,vanilla);
        if(vanilla) {
            radar(g);
            if(leapHeads!=0)drawPlayers(g,mc,leapHeads);
            else drawOwnArrow(g,mc); // Keep the raw server-map arrow visible too.
            return;
        }
        for(var c:layout.cells) if(c.known() && inside(c) && c.leader==c) labelRoom(g,c,peek);
        radar(g);
        drawPlayers(g,mc,leapHeads);
    }
    private static void labelRoom(GuiGraphicsExtractor g,DungeonLayout.Cell c,boolean peek) {
        int mx=px(c.col),my=pz(c.row);
        int minX=mx,maxX=mx,minY=my,maxY=my,parts=1;
        for(var other:layout.cells) if(other!=c && other.leader==c) {
            int cx=px(other.col),cy=pz(other.row);
            minX=Math.min(minX,cx);minY=Math.min(minY,cy);
            maxX=Math.max(maxX,cx);maxY=Math.max(maxY,cy);parts++;
        }
        if(parts!=3 || minX==maxX || minY==maxY) {
            mx=(minX+maxX)/2;my=(minY+maxY)/2;
        } else {
            for(var part:layout.cells) if(part.leader==c) {
                int col=part.col,row=part.row;
                if((part.joins(layout.cell(col+1,row))||part.joins(layout.cell(col-1,row))) &&
                    (part.joins(layout.cell(col,row+1))||part.joins(layout.cell(col,row-1)))) {mx=px(col);my=pz(row);break;}
            }
        }
        int mark=c.checkmark;
        if(mark==0 && c.color()==18 && on("whiteCheckBlood") && DungeonRun.watcherDone) mark=34;
        boolean puzzle=c.color()==66 || c.color()==62;
        int mode=number("roomLabels",0,3);
        boolean labels=on("dungeonMap.showRoomLabels");
        boolean showName=peek || labels && mode!=2 || puzzle && on("showPuzzleNames");
        boolean showCount=c.total()>0 && (peek || labels && mode!=1 || on("numberCheckmarks"));
        int text=c.visited || !on("darkenUnexplored")?0xffffffff:0xffcccccc;
        int status=switch(mark) {case 30->0xff6cff78;case 18->0xffff6066;case 34->0xffffffff;default->text;};
        boolean colorPuzzle=puzzle && on("changePuzzleColor");
        String name=c.title();
        if(c.mimic && on("showMimic") && !DungeonRun.stats.mimic) name="Mimic";
        int width=Math.min(44,size+maxX-minX);
        if(showName || name.equals("Mimic")) label(g,name,mx,my-7,width,on("roomNameCheckmarkColor")||colorPuzzle?status:text,.5f);
        if(showCount) label(g,(on("showSecretsProgress")?c.found()+"/":"")+c.total(),mx,my+3,width,status,.5f);
        if(mark==0 || on("dungeonMap.hideCheckmarks") || colorPuzzle && showName || showCount && (on("numberCheckmarks") || on("showSecretsProgress"))) return;
        int tx=on("centerCheckmarks")?mx:px(c.col),ty=on("centerCheckmarks")?my:pz(c.row);
        float scale=(number("markScale",50,151)+50)/100f;
        if(number("checkStyle",0,2)==1 && c.checkmark!=0 && data!=null) {
            var pose=g.pose();pose.pushMatrix();pose.translate(tx,ty);pose.scale(scale,scale);
            for(int i=-5;i<=4;i++) for(int j=-4;j<=4;j++) {
                int p=pixel(px(c.col)+i,pz(c.row)+j);
                if(p==mark) g.fill(i,j,i+1,j+1,status);
            }
            pose.popMatrix();
        } else label(g,mark==18?"✖":"✔",tx,ty-Math.round(2.5f*scale),size,status,.62f*scale);
    }
    private static void drawPlayers(GuiGraphicsExtractor g,Minecraft mc,int leapHeads) {
        boolean names=leapHeads>0 || on("showPlayerNames") || on("spiritLeapNames") && !mc.player.getMainHandItem().isEmpty() &&
            Set.of("SPIRIT_LEAP","INFINITE_SPIRIT_LEAP","INFINILEAP").contains(id(mc.player.getMainHandItem()));
        int n=leapHeads>0?leapHeads:number("headSize",3,10)+3;
        boolean ownArrow=on("useVanillaOwnHead");
        for(var p:players.values()) {
            if(leapHeads>0&&!p.self&&!p.identified)continue;
            var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(p.name);
            if(p.self && ownArrow) {
                // Draw yourself last, above teammate heads and room/radar markers.
            } else if((leapHeads>0||on("dungeonMap.showSelfHead")) && (p.self || info!=null)) {
                if(leapHeads>0||on("headBorder")) g.fill(p.x-n/2-1,p.y-n/2-1,p.x-n/2+n+1,p.y-n/2+n+1,tint("headBorderColor",0xff141414));
                PlayerFaceExtractor.extractRenderState(g,p.self?mc.player.getSkin():info.getSkin(),p.x-n/2,p.y-n/2,n);
            } else g.fill(p.x-1,p.y-1,p.x+2,p.y+2,DungeonMobs.classColor(p.name));
            if(names && (!p.self || on("showOwnName"))) {
                String name=p.name;
                if(on("showPlayerRanks") && info!=null && info.getTabListDisplayName()!=null) {
                    String raw=clean(info.getTabListDisplayName().getString());
                    var rank=RANK.matcher(raw);
                    if(rank.find()) name=rank.group()+" "+name;
                }
                int half=p.self&&ownArrow?(number("ownArrowSize",6,13)+8)/2:n/2;
                label(g,name,p.x,p.y-half-5,44,-1,.5f);
            }
        }
        if(ownArrow)drawOwnArrow(g,mc);
    }
    private static void drawOwnArrow(GuiGraphicsExtractor g,Minecraft mc) {
        var marker=players.values().stream().filter(Marker::self).findFirst().orElse(null);
        if(marker==null||mc.player==null)return;
        float scale=(number("ownArrowSize",6,13)+8)/13f;
        var pose=g.pose();pose.pushMatrix();pose.translate(marker.x,marker.y);
        pose.rotate((float)Math.toRadians(mc.player.getYRot()+180));pose.scale(scale,scale);
        // Larger lime arrow, white edge and thick dark silhouette: readable on every room color.
        arrowShape(g,13,-7,2,0xf5000000);
        arrowShape(g,11,-6,1,0xffffffff);
        arrowShape(g,9,-5,0,0xff80ff40);
        pose.popMatrix();
    }
    private static void arrowShape(GuiGraphicsExtractor g,int rows,int top,int notchTop,int color) {
        for(int i=0;i<rows;i++) {
            int half=i/2,y=top+i;
            if(y<notchTop)g.fill(-half,y,half+1,y+1,color);
            else {
                // Split the tail around a V-shaped cutout; inset each layer to retain its outline.
                int gap=(y-notchTop)/2;
                g.fill(-half,y,-gap,y+1,color);g.fill(gap+1,y,half+1,y+1,color);
            }
        }
    }
    private static final java.util.regex.Pattern RANK=java.util.regex.Pattern.compile("\\[(?:VIP|MVP|YOUTUBE|ADMIN|MOD|GM)\\+*]");
    private static void radar(GuiGraphicsExtractor g) {
        if(!on("radar")) return;
        for(var e:DungeonMobs.radar.entrySet()) {
            var mob=e.getKey();
            if(!mob.isAlive()) continue;
            int x=x(mob.getX()),z=z(mob.getZ());
            if(x<2 || z<2 || x>=126 || z>=126) continue;
            boolean head=on("radarHeads");
            var item=mob instanceof net.minecraft.world.entity.LivingEntity living?
                living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD):net.minecraft.world.item.ItemStack.EMPTY;
            var profile=item.get(DataComponents.PROFILE);
            head&=profile!=null || mob instanceof net.minecraft.client.player.AbstractClientPlayer;
            int n=head?number("radarSize",3,10)+3:3;
            if(on(head?"radarHeadsBorder":"starMobBorder")) g.fill(x-n/2-1,z-n/2-1,x-n/2+n+1,z-n/2+n+1,tint("radarBorderColor",0xff101010));
            if(head && mob instanceof net.minecraft.client.player.AbstractClientPlayer p)
                PlayerFaceExtractor.extractRenderState(g,p.getSkin(),x-n/2,z-n/2,n);
            else if(head) PlayerFaceExtractor.extractRenderState(g,profile,x-n/2,z-n/2,n);
            else g.fill(x-1,z-1,x+2,z+2,e.getValue()|0xff000000);
        }
    }
    static void label(GuiGraphicsExtractor g,String text,int x,int y,int width,int color,float maxScale) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(maxScale,width/(float)Math.max(1,font.width(text)));
        var pose=g.pose();pose.pushMatrix();pose.translate(x,y);pose.scale(scale,scale);
        g.text(font,text,-font.width(text)/2,0,color,true);pose.popMatrix();
    }
}
