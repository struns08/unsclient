package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.text.NumberFormat;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.Pricing;

/** A searchable terminal for item locations already synced on this profile. */
final class ItemSearchScreen extends Screen {
    private static final int CELL=25, LINE=20;
    private enum Sort {
        MOST_VALUE("Most expensive"), LEAST_VALUE("Least expensive"),
        MOST_ITEMS("Most items"), LEAST_ITEMS("Least items"), NAME("Name A–Z");
        final String label;
        Sort(String label) { this.label=label; }
    }
    private static final class Group {
        final ItemStack stack;
        final String name;
        final List<ItemSearchData.Entry> locations=new ArrayList<>();
        long count;
        double unitPrice;
        boolean priced;
        Group(ItemSearchData.Entry e) { stack=e.stack();name=e.name(); }
        double value() { return unitPrice*count; }
    }
    private final Screen previous;
    private List<ItemSearchData.Entry> all=List.of();
    private List<Group> filtered=List.of();
    private List<ItemSearchData.Source> sources=List.of();
    private EditBox search;
    private int left,top,panelW,panelH,gridX,gridY,gridW,gridH,columns,rows,detailX,detailW;
    private int scroll,locationScroll,category,sortIndex,dropdownScroll;
    private boolean sourceOpen,sortOpen;
    private Group selected;

    ItemSearchScreen(Screen previous) { super(Component.literal("Item Search"));this.previous=previous; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta) {}

    @Override protected void init() {
        panelW=Math.max(200,Math.min(650,width-20));
        panelH=Math.max(150,Math.min(420,height-20));
        left=(width-panelW)/2;top=(height-panelH)/2;
        detailW=Math.min(182,Math.max(110,panelW/3));
        detailX=left+panelW-detailW-10;
        gridX=left+10;gridY=top+90;
        gridW=detailX-gridX-10;gridH=panelH-115;
        columns=Math.max(1,gridW/CELL);rows=Math.max(1,gridH/CELL);
        search=new EditBox(font,left+10,top+30,panelW-20,20,Component.literal("Search items"));
        search.setMaxLength(100);
        search.setHint(Component.literal("Search items or locations..."));
        search.setResponder(s->{scroll=0;selected=null;filter();});
        addRenderableWidget(search);
        sources=Arrays.stream(ItemSearchData.Source.values()).filter(ItemSearchData.Source::enabled).toList();
        sortIndex=UnsClient.STATS.option("itemSearchSort",Sort.MOST_ITEMS.ordinal(),Sort.values().length);
        all=ItemSearchData.collect(minecraft);
        filter();
        setInitialFocus(search);
    }

    private void filter() {
        String query=search==null?"":search.getValue().strip().toLowerCase(Locale.ROOT);
        ItemSearchData.Source source=category==0?null:sources.get(category-1);
        Map<Integer,List<Group>> buckets=new HashMap<>();
        List<Group> groups=new ArrayList<>();
        boolean bazaar=UnsClient.STATS.flag("itemSearchBazaar",false);
        for(var entry:all) {
            if(source!=null && entry.source()!=source) continue;
            if(!query.isEmpty() && !entry.name().toLowerCase(Locale.ROOT).contains(query)
                    && !entry.location().toLowerCase(Locale.ROOT).contains(query)) continue;
            int hash=ItemStack.hashItemAndComponents(entry.stack());
            List<Group> candidates=buckets.computeIfAbsent(hash,k->new ArrayList<>());
            Group group=null;
            for(Group candidate:candidates)
                if(candidate.name.equals(entry.name()) && ItemStack.isSameItemSameComponents(candidate.stack,entry.stack())) {
                    group=candidate;break;
                }
            if(group==null) {
                group=new Group(entry);groups.add(group);candidates.add(group);
                String id=SackValues.id(entry.stack());
                if(!id.isBlank()) {
                    if(bazaar) {
                        long price=Pricing.INSTANCE.getPrice(id);
                        if(price>0) {group.unitPrice=price;group.priced=true;}
                    } else {
                        Float price=ItemData.INSTANCE.getNpcSellPrice(id);
                        if(price!=null && price>=0) {group.unitPrice=price;group.priced=true;}
                    }
                }
            }
            group.locations.add(entry);
            group.count=entry.count()>Long.MAX_VALUE-group.count?Long.MAX_VALUE:group.count+entry.count();
        }
        Comparator<Group> name=Comparator.comparing(g->g.name,String.CASE_INSENSITIVE_ORDER);
        Comparator<Group> comparator=switch(Sort.values()[sortIndex]) {
            case MOST_VALUE -> Comparator.<Group>comparingInt(g->g.priced?0:1).thenComparing(Comparator.comparingDouble(Group::value).reversed());
            case LEAST_VALUE -> Comparator.<Group>comparingInt(g->g.priced?0:1).thenComparingDouble(Group::value);
            case MOST_ITEMS -> Comparator.comparingLong((Group g)->g.count).reversed();
            case LEAST_ITEMS -> Comparator.comparingLong(g->g.count);
            case NAME -> name;
        };
        groups.sort(comparator.thenComparing(name));
        filtered=List.copyOf(groups);
        scroll=Math.clamp(scroll,0,maxScroll());
    }
    private int maxScroll() { return Math.max(0,(filtered.size()+columns-1)/columns-rows); }
    private int sourceX() { return left+10; }
    private int sourceW() { return Math.min(135,(panelW-30)/2); }
    private int sortX() { return sourceX()+sourceW()+5; }
    private int sortW() { return Math.min(145,left+panelW-10-sortX()); }
    private int dropdownRows() { return Math.max(1,(height-top-82)/LINE); }
    private static String number(long value) {return NumberFormat.getIntegerInstance(Locale.US).format(value);}
    private static String shortNumber(double value) {
        if(value>=1_000_000_000) return String.format(Locale.US,"%.1fb",value/1_000_000_000);
        if(value>=1_000_000) return String.format(Locale.US,"%.1fm",value/1_000_000);
        if(value>=10_000) return String.format(Locale.US,"%.1fk",value/1_000);
        return number((long)value);
    }
    private boolean inside(double x,double y,int a,int b,int w,int h) {return x>=a && x<a+w && y>=b && y<b+h;}
    private void label(GuiGraphicsExtractor g,String text,int x,int y,int max,int color) {
        g.text(font,font.plainSubstrByWidth(text,Math.max(0,max)),x,y,color,false);
    }
    private void button(GuiGraphicsExtractor g,int x,int y,int w,String text,boolean open) {
        g.fill(x,y,x+w,y+20,open?0xff4a304b:0xff272331);
        label(g,text,x+6,y+6,w-20,0xffff9fe1);
        g.text(font,open?"▲":"▼",x+w-11,y+6,0xffd8b8d3,false);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        g.fill(0,0,width,height,0xb0070910);
        g.fill(left,top,left+panelW,top+panelH,0xf20c1019);
        g.fill(left,top,left+panelW,top+2,Ui.ACCENT);
        g.text(font,Component.literal("ITEM SEARCH").withStyle(net.minecraft.ChatFormatting.BOLD),left+10,top+11,Ui.ACCENT,false);
        g.text(font,"×",left+panelW-18,top+10,0xffd7d9e1,false);
        button(g,sourceX(),top+57,sourceW(),category==0?"All sources":sources.get(category-1).label,sourceOpen);
        button(g,sortX(),top+57,sortW(),Sort.values()[sortIndex].label,sortOpen);
        g.fill(gridX-2,gridY-2,gridX+columns*CELL+2,gridY+rows*CELL+2,0xff151522);
        Group hovered=null;
        for(int row=0;row<rows;row++) for(int col=0;col<columns;col++) {
            int index=(scroll+row)*columns+col;
            int x=gridX+col*CELL,y=gridY+row*CELL;
            g.fill(x,y,x+CELL-1,y+CELL-1,0xff242332);
            if(index>=filtered.size()) continue;
            Group item=filtered.get(index);
            boolean hover=inside(mx,my,x,y,CELL-1,CELL-1) && !sourceOpen && !sortOpen;
            if(item==selected || hover) g.fill(x,y,x+CELL-1,y+CELL-1,item==selected?0xff5a3457:0xff443447);
            g.item(item.stack,x+4,y+3);
            if(item.count>1) {
                String count=shortNumber(item.count);
                g.text(font,count,x+CELL-2-font.width(count),y+CELL-10,0xffffffff,true);
            }
            if(hover) hovered=item;
        }
        if(filtered.isEmpty()) label(g,all.isEmpty()?"Open storage to sync items.":"No matching items.",gridX+4,gridY+8,gridW-8,0xffaab2c7);
        g.fill(detailX,gridY-2,left+panelW-10,top+panelH-23,0xff171923);
        if(selected==null) {
            label(g,"SELECT AN ITEM",detailX+8,gridY+8,detailW-16,Ui.ACCENT);
            label(g,"Click an item to see",detailX+8,gridY+25,detailW-16,0xffb4bac8);
            label(g,"where it is stored.",detailX+8,gridY+37,detailW-16,0xffb4bac8);
        } else {
            g.item(selected.stack,detailX+8,gridY+7);
            label(g,selected.name,detailX+29,gridY+7,detailW-37,0xfff2f1f8);
            label(g,number(selected.count)+" items",detailX+29,gridY+18,detailW-37,0xffb4bac8);
            String price=selected.priced?shortNumber(selected.value())+" coins":"Price unavailable";
            label(g,price,detailX+8,gridY+31,detailW-16,0xffffd78c);
            label(g,UnsClient.STATS.flag("itemSearchBazaar",false)?"BAZAAR VALUE":"NPC SELL VALUE",detailX+8,gridY+43,detailW-16,0xffaab2c7);
            label(g,"LOCATIONS",detailX+8,gridY+59,detailW-16,Ui.ACCENT);
            int slots=Math.max(0,(gridH-78)/LINE);
            for(int i=0;i<slots && i+locationScroll<selected.locations.size();i++) {
                var e=selected.locations.get(i+locationScroll);
                int y=gridY+73+i*LINE;
                if(inside(mx,my,detailX+4,y,detailW-8,LINE)) g.fill(detailX+4,y,detailX+detailW-4,y+LINE,0xff3c3040);
                label(g,e.location(),detailX+8,y+1,detailW-16,0xfff2f1f8);
                label(g,number(e.count())+(e.command()!=null || e.source()==ItemSearchData.Source.CHESTS?"  ›":""),detailX+8,y+11,detailW-16,0xffb4bac8);
            }
        }
        String footer=filtered.size()+" items · "+(UnsClient.STATS.flag("itemSearchBazaar",false)?"Bazaar":"NPC sell")+" · Scroll to browse";
        label(g,footer,left+10,top+panelH-12,panelW-20,0xff929bb0);
        super.extractRenderState(g,mx,my,delta);
        if(sourceOpen) {
            dropdown(g,sourceX(),top+77,sourceW(),sourceLabels(),category,mx,my);
        } else if(sortOpen) {
            dropdown(g,sortX(),top+77,sortW(),Arrays.stream(Sort.values()).map(s->s.label).toList(),sortIndex,mx,my);
        } else if(hovered!=null) g.setTooltipForNextFrame(font,hovered.stack,mx,my);
    }
    private List<String> sourceLabels() {
        List<String> result=new ArrayList<>();result.add("All sources");
        for(var source:sources) result.add(source.label);
        return result;
    }
    private void dropdown(GuiGraphicsExtractor g,int x,int y,int w,List<String> labels,int current,int mx,int my) {
        int shown=Math.min(dropdownRows(),labels.size());
        for(int i=0;i<shown;i++) {
            int index=i+dropdownScroll,rowY=y+i*LINE;
            g.fill(x,rowY,x+w,rowY+LINE,inside(mx,my,x,rowY,w,LINE)?0xff523752:0xff252230);
            label(g,labels.get(index),x+6,rowY+6,w-12,index==current?0xffff85d5:0xffe4e3ec);
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        if(e.button()!=InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(e,doubleClick);
        double x=e.x(),y=e.y();
        if(x>=left+panelW-27 && x<left+panelW && y>=top && y<top+27) {onClose();return true;}
        if(sourceOpen || sortOpen) {
            int dx=sourceOpen?sourceX():sortX(),dw=sourceOpen?sourceW():sortW();
            int n=sourceOpen?sources.size()+1:Sort.values().length;
            if(inside(x,y,dx,top+77,dw,Math.min(n,dropdownRows())*LINE)) {
                int index=dropdownScroll+(int)((y-top-77)/LINE);
                if(sourceOpen) category=index;
                else {sortIndex=index;UnsClient.STATS.setOption("itemSearchSort",index);}
                scroll=0;locationScroll=0;selected=null;filter();
            }
            sourceOpen=false;sortOpen=false;
            return true;
        }
        if(inside(x,y,sourceX(),top+57,sourceW(),20)) {dropdownScroll=0;sourceOpen=true;return true;}
        if(inside(x,y,sortX(),top+57,sortW(),20)) {dropdownScroll=0;sortOpen=true;return true;}
        if(inside(x,y,gridX,gridY,columns*CELL,rows*CELL)) {
            int col=(int)(x-gridX)/CELL,row=(int)(y-gridY)/CELL;
            int index=(scroll+row)*columns+col;
            if(index<filtered.size()) {selected=filtered.get(index);locationScroll=0;}
            return true;
        }
        if(selected!=null && inside(x,y,detailX+4,gridY+73,detailW-8,Math.max(0,gridH-78))) {
            int index=locationScroll+(int)(y-gridY-73)/LINE;
            if(index<selected.locations.size()) openLocation(selected.locations.get(index));
            return true;
        }
        return super.mouseClicked(e,doubleClick);
    }
    private void openLocation(ItemSearchData.Entry entry) {
        if(entry.command()!=null && minecraft.getConnection()!=null && SkyblockContext.onSkyblock(minecraft)) {
            minecraft.gui.setScreen(null);
            minecraft.getConnection().sendCommand(entry.command());
        } else if(entry.source()==ItemSearchData.Source.CHESTS) {
            ItemSearchChests.highlight(entry.location());
            minecraft.gui.setScreen(null);
        }
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(sourceOpen || sortOpen) {
            int count=sourceOpen?sources.size()+1:Sort.values().length;
            dropdownScroll=Math.clamp(dropdownScroll-(int)Math.signum(vertical),0,Math.max(0,count-dropdownRows()));
            return true;
        }
        if(selected!=null && inside(x,y,detailX,gridY,detailW,gridH)) {
            int slots=Math.max(0,(gridH-78)/LINE);
            locationScroll=Math.clamp(locationScroll-(int)Math.signum(vertical)*2,0,Math.max(0,selected.locations.size()-slots));
            return true;
        }
        if(inside(x,y,gridX,gridY,columns*CELL,rows*CELL)) {
            scroll=Math.clamp(scroll-(int)Math.signum(vertical)*3,0,maxScroll());return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public void onClose() {minecraft.gui.setScreen(previous);}
}
