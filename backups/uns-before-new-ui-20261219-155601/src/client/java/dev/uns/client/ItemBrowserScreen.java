package dev.uns.client;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Searchable local item and recipe browser. */
final class ItemBrowserScreen extends Screen {
    private static final int BG=0xff171b2c, PANEL=0xff20253a, CARD=0xff282e46, BORDER=0xff39415d,
        TEXT=0xffeef0ff, MUTED=0xffaeb5d2, DIM=0xff818bab, ACCENT=0xffa997ff, SELECT=0xff383356;
    private final UnsScreen previous;
    private List<ItemCatalog.Entry> results=List.of();
    private ItemCatalog.Entry selected;
    private final Deque<ItemCatalog.Entry> history=new ArrayDeque<>();
    private EditBox search;
    private int x,y,w,h,split, listTop, listBottom, first, detailScroll, maxDetail, recipeIndex;
    private int mouseX, mouseY;
    private boolean showingUsages;
    private String hoverName;
    private final List<Link> links=new ArrayList<>();
    private record Link(int x,int y,int w,int h,Runnable action) {
        boolean contains(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }
    ItemBrowserScreen(UnsScreen previous) {
        super(Component.literal("Item browser")); this.previous=previous;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {}
    @Override protected void init() {
        w=Math.min(780,Math.max(1,width-16)); h=Math.min(480,Math.max(1,height-16));
        x=(width-w)/2; y=(height-h)/2; split=x+Math.max(100,Math.round(w*.39f));
        listTop=y+83; listBottom=y+h-10;
        search=addRenderableWidget(new EditBox(font,x+17,y+53,Math.max(20,split-x-29),16,Component.literal("Search items")));
        search.setBordered(false); search.setMaxLength(100); search.setHint(Component.literal("Search items..."));
        search.setResponder(this::filter);
        filter(search.getValue());
    }
    private void filter(String value) {
        String q=value.trim().toLowerCase(Locale.ROOT);
        results=ItemCatalog.all().stream().filter(e -> q.isEmpty()
            || e.name().toLowerCase(Locale.ROOT).contains(q)
            || e.id().toLowerCase(Locale.ROOT).contains(q.replace(' ','_'))).toList();
        selected=results.isEmpty()?null:results.getFirst();
        first=0; detailScroll=0; recipeIndex=0; showingUsages=false; history.clear();
    }
    private void box(GuiGraphicsExtractor g,int l,int t,int r,int b,int color) {
        if(r>l && b>t) g.fill(l,t,r,b,color);
    }
    private void text(GuiGraphicsExtractor g,String s,int l,int t,int color) {
        g.text(font,s,l,t,color,false);
    }
    private String fit(String s,int max) {
        if(font.width(s)<=max) return s;
        while(!s.isEmpty() && font.width(s+"...")>max) s=s.substring(0,s.offsetByCodePoints(s.length(),-1));
        return s+"...";
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        mouseX=mx; mouseY=my; hoverName=null;
        box(g,0,0,width,height,0x77101426);
        box(g,x,y,x+w,y+h,BORDER); box(g,x+1,y+1,x+w-1,y+h-1,BG);
        text(g,"UNS  /  ITEM BROWSER",x+12,y+9,ACCENT);
        text(g,"Search SkyBlock items and recipes",x+12,y+26,MUTED);
        int backX=x+w-56;
        box(g,backX,y+8,x+w-8,y+29,CARD); text(g,"Back",backX+10,y+14,TEXT);
        links.clear();
        box(g,x+8,y+46,split-5,y+76,BORDER); box(g,x+9,y+47,split-6,y+75,PANEL);
        box(g,x+8,listTop,split-5,listBottom,PANEL);
        box(g,split+3,y+46,x+w-8,listBottom,PANEL);
        int visible=Math.max(0,(listBottom-listTop-4)/25);
        first=Math.max(0,Math.min(first,Math.max(0,results.size()-visible)));
        g.enableScissor(x+8,listTop,split-5,listBottom);
        for(int i=0;i<visible && first+i<results.size();i++) {
            var entry=results.get(first+i); int row=listTop+2+i*25;
            if(entry==selected || (mx>=x+8 && mx<split-5 && my>=row && my<row+24))
                box(g,x+10,row,split-7,row+24,entry==selected?SELECT:CARD);
            g.item(entry.stack(),x+13,row+4);
            text(g,fit(entry.name(),split-x-42),x+35,row+8,entry==selected?TEXT:MUTED);
        }
        if(results.isEmpty()) text(g,"No matching items",x+15,listTop+9,DIM);
        g.disableScissor();
        if(visible>0 && results.size()>visible) {
            int track=listBottom-listTop-4, thumb=Math.max(10,track*visible/results.size());
            int pos=(track-thumb)*first/Math.max(1,results.size()-visible);
            box(g,split-9,listTop+2+pos,split-7,listTop+2+pos+thumb,ACCENT);
        }
        g.enableScissor(split+4,y+47,x+w-9,listBottom-1);
        drawDetail(g);
        g.disableScissor();
        if(hoverName!=null) g.setTooltipForNextFrame(Component.literal(hoverName),mx,my);
        super.extractRenderState(g,mx,my,delta);
    }
    private void drawDetail(GuiGraphicsExtractor g) {
        if(selected==null) { text(g,"Select an item",split+15,y+58,DIM); maxDetail=0; return; }
        int l=split+15, top=y+56-detailScroll, right=x+w-18;
        g.item(selected.stack(),l,top);
        text(g,fit(selected.name(),right-l-25),l+24,top+2,TEXT);
        text(g,fit(selected.id(),right-l-24),l+24,top+14,DIM);
        int cy=top+33;
        box(g,l,cy,right,cy+1,BORDER); cy+=9;
        text(g,"Recipes",l,cy,showingUsages?MUTED:ACCENT);
        text(g,"Used in",l+54,cy,showingUsages?ACCENT:MUTED);
        links.add(new Link(l,cy-3,49,16,()->{showingUsages=false;detailScroll=0;}));
        links.add(new Link(l+51,cy-3,48,16,()->{showingUsages=true;detailScroll=0;}));
        cy+=18;
        var recipes=selected.recipes();
        if(showingUsages) {
            var used=ItemCatalog.usedIn(selected.id());
            if(used.isEmpty()) {text(g,"No known uses in the catalog.",l,cy,MUTED);cy+=17;}
            for(var item:used) {
                box(g,l,cy,right,cy+23,CARD);
                g.item(item.stack(),l+3,cy+3);
                text(g,fit(item.name(),right-l-27),l+24,cy+7,TEXT);
                links.add(new Link(l,cy,right-l,23,()->navigate(item)));
                cy+=25;
            }
        }
        else if(recipes.isEmpty()) { text(g,"No recipe in the catalog.",l,cy,MUTED); cy+=17; }
        else {
            recipeIndex=Math.min(recipeIndex,recipes.size()-1);
            var recipe=recipes.get(recipeIndex);
            text(g,recipe.type().replace('_',' ').toUpperCase(Locale.ROOT)+"  x"+recipe.count(),l,cy,TEXT);
            if(recipes.size()>1) {
                int nx=right-46;
                box(g,nx,cy-3,nx+20,cy+13,CARD); text(g,"<",nx+7,cy,TEXT);
                box(g,nx+24,cy-3,nx+44,cy+13,CARD); text(g,">",nx+31,cy,TEXT);
                links.add(new Link(nx,cy-3,20,16,()->{recipeIndex=(recipeIndex+recipes.size()-1)%recipes.size(); detailScroll=0;}));
                links.add(new Link(nx+24,cy-3,20,16,()->{recipeIndex=(recipeIndex+1)%recipes.size(); detailScroll=0;}));
            }
            cy+=16;
            if(!recipe.grid().isEmpty()) {
                for(int i=0;i<recipe.grid().size();i++) {
                    int gx=l+(i%3)*23, gy=cy+(i/3)*23;
                    ingredient(g,recipe.grid().get(i),gx,gy);
                }
                cy+=74;
            }
            for(String input:recipe.inputs()) {
                ingredient(g,input,l,cy);
                var item=ItemCatalog.find(ItemCatalog.ingredientId(input));
                text(g,fit((item==null?ItemCatalog.ingredientId(input):item.name())+
                    (ItemCatalog.quantity(input).isEmpty()?"":" x"+ItemCatalog.quantity(input)),right-l-28),l+25,cy+7,MUTED);
                cy+=25;
            }
            if(recipe.coins()>0) { text(g,"Coins: "+recipe.coins(),l,cy,MUTED);cy+=15; }
            if(recipe.duration()>0) { text(g,"Time: "+recipe.duration()+"s",l,cy,MUTED);cy+=15; }
        }
        cy+=5; box(g,l,cy,right,cy+1,BORDER); cy+=9;
        text(g,"ITEM DETAILS",l,cy,ACCENT);cy+=15;
        for(String line:selected.lore()) {
            if(line.isEmpty()) {cy+=5;continue;}
            for(String part:wrap(line,right-l)) { text(g,part,l,cy,MUTED);cy+=11; }
        }
        maxDetail=Math.max(0,cy+detailScroll-(listBottom-8));
        if(detailScroll>maxDetail) detailScroll=maxDetail;
    }
    private List<String> wrap(String s,int width) {
        List<String> out=new ArrayList<>(); String line="";
        for(String word:s.split(" ")) {
            String next=line.isEmpty()?word:line+" "+word;
            if(!line.isEmpty() && font.width(next)>width) {out.add(line);line=word;}
            else line=next;
        }
        if(!line.isEmpty()) out.add(fit(line,width));
        return out;
    }
    private void ingredient(GuiGraphicsExtractor g,String value,int l,int t) {
        box(g,l,t,l+21,t+21,BORDER);box(g,l+1,t+1,l+20,t+20,CARD);
        if(value.isEmpty()) return;
        var item=ItemCatalog.find(ItemCatalog.ingredientId(value));
        if(item!=null) {
            g.item(item.stack(),l+2,t+2);
            links.add(new Link(l,t,21,21,()->navigate(item)));
            if(mouseX>=l && mouseX<l+21 && mouseY>=t && mouseY<t+21 && mouseY>=y+47 && mouseY<listBottom)
                hoverName=item.name();
        } else text(g,"?",l+7,t+6,DIM);
        String amount=ItemCatalog.quantity(value);
        if(!amount.isEmpty() && !amount.equals("1")) text(g,amount,l+10,t+12,TEXT);
    }
    private void navigate(ItemCatalog.Entry item) {
        if(selected!=null && selected!=item) history.push(selected);
        selected=item; recipeIndex=0;detailScroll=0;showingUsages=false;
    }
    private void goBack() {
        selected=history.pop(); recipeIndex=0;detailScroll=0;showingUsages=false;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()!=0) return super.mouseClicked(event,doubleClick);
        double a=event.x(),b=event.y();
        if(a>=x+w-56 && a<x+w-8 && b>=y+8 && b<y+29) {
            if(history.isEmpty()) onClose(); else goBack();
            return true;
        }
        for(Link link:links) if(b>=y+47 && b<listBottom && link.contains(a,b)) {link.action().run();return true;}
        if(a>=x+8 && a<split-5 && b>=listTop && b<listBottom) {
            int index=first+(int)((b-listTop-2)/25);
            if(index>=0 && index<results.size()) navigate(results.get(index));
            return true;
        }
        if(a>=x+8 && a<split-5 && b>=y+46 && b<y+76) {
            setFocused(search);search.setFocused(true);return true;
        }
        return super.mouseClicked(event,doubleClick);
    }
    @Override public boolean mouseScrolled(double a,double b,double horizontal,double vertical) {
        if(b<listTop || b>listBottom) return true;
        if(a<split) first-= (int)Math.signum(vertical)*3;
        else detailScroll=Math.max(0,Math.min(maxDetail,detailScroll-(int)Math.round(vertical*24)));
        return true;
    }
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if(event.key()==256 && !history.isEmpty()) {
            goBack();return true;
        }
        return super.keyPressed(event);
    }
    @Override public void onClose() { minecraft.gui.setScreen(previous); }
}
