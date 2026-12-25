package dev.uns.client.dungeon;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.DungeonTools;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

final class RoomPreview extends Screen {
    private final Screen back;
    private List<RoomIndex.Template> rooms;
    private int index,level=69;
    private int[][] pixels;
    private Room room;
    RoomPreview(Screen back) {super(Component.literal("Room preview"));this.back=back;}
    @Override public void onClose() {minecraft.gui.setScreen(back);}
    @Override public boolean keyPressed(KeyEvent key) {
        switch(key.key()) {
            case InputConstants.KEY_LEFT -> index--;
            case InputConstants.KEY_RIGHT -> index++;
            case InputConstants.KEY_UP -> level=Math.min(160,level+1);
            case InputConstants.KEY_DOWN -> level=Math.max(1,level-1);
            default -> {return super.keyPressed(key);}
        }
        pixels=null;return true;
    }
    private void slice() {
        index=Math.floorMod(index,rooms.size());
        var t=rooms.get(index);
        room=new Room(t,BlockPos.ZERO,Room.Direction.NW);
        int w=16,h=16;
        for(var c:t.tiles()) {w=Math.max(w,c.getX()+16);h=Math.max(h,c.getZ()+16);}
        pixels=new int[w][h];
        for(int block:t.blocks()) {
            int x=block>>>24,z=block>>8&255,y=block>>16&255;
            if(x<w && z<h && y<=level && y>=level-8) pixels[x][z]=y;
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt) {
        super.extractRenderState(g,mx,my,dt);
        if(rooms==null && !RoomIndex.ready().isEmpty()) {
            String filter=DungeonTools.text("preview","").strip().toLowerCase(Locale.ROOT);
            rooms=RoomIndex.ready().stream().filter(t->(t.id()+" "+t.data().info()).toLowerCase(Locale.ROOT).contains(filter)).toList();
        }
        if(rooms==null || rooms.isEmpty()) {
            g.centeredText(font,Component.literal(rooms==null?"Loading rooms…":"No matching rooms. Press Esc to change your filter."),width/2,height/2,-1);return;
        }
        if(pixels==null) slice();
        int zoom=Math.max(1,Math.min((width-40)/pixels.length,(height-70)/pixels[0].length));
        int left=(width-zoom*pixels.length)/2,top=(height-zoom*pixels[0].length)/2;
        g.centeredText(font,Component.literal(room.name+"   ·   "+(index+1)+" / "+rooms.size()+"   ·   Y "+level),width/2,12,0xffffcc55);
        g.centeredText(font,Component.literal("← → Room     ↑ ↓ Height     Hover a marker for its name     Esc Back"),width/2,height-20,-1);
        for(int x=0;x<pixels.length;x++) for(int z=0;z<pixels[x].length;z++) {
            int y=pixels[x][z];if(y==0) continue;
            int c=0xff23334a+0x090909*(8-level+y);
            g.fill(left+x*zoom,top+z*zoom,left+(x+1)*zoom,top+(z+1)*zoom,c);
        }
        String hint="";
        for(var s:room.secrets) {
            int x=left+s.x()*zoom+zoom/2,z=top+s.z()*zoom+zoom/2;
            g.fill(x-2,z-2,x+3,z+3,DungeonSecrets.tint(s.category()));
            if(Math.abs(x-mx)<5 && Math.abs(z-my)<5) hint=s.secretName()+"   Y "+s.y();
        }
        if(!hint.isEmpty()) g.centeredText(font,Component.literal(hint),width/2,height-32,0xffffff55);
    }
}
