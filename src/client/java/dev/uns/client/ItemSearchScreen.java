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
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** A searchable terminal for item locations already synced on this profile. */
final class ItemSearchScreen extends Screen {
    private static final int CELL=25, LINE=20;
    private static final int TREE_ROW_START=28,TREE_ROW_HEIGHT=22;
    private enum Sort {
        MOST_VALUE("Most expensive"), LEAST_VALUE("Least expensive"),
        MOST_ITEMS("Most items"), LEAST_ITEMS("Least items"), NAME("Name A–Z");
        final String label;
        Sort(String label) { this.label=label; }
    }
    private enum RecipeView { TREE, CRAFTING }
    private record TreeRow(String path,RecipeBrowserData.Ingredient ingredient,long count,int depth,boolean expandable,boolean expanded) {}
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
    private final ItemSearchData.Entry initialRecipe;
    private long recipeTargetCount=1;
    private List<ItemSearchData.Entry> all=List.of();
    private List<Group> recipeCatalog=List.of();
    private List<Group> filtered=List.of();
    private List<ItemSearchData.Source> sources=List.of();
    private EditBox search;
    private EditBox transferAmount;
    private int left,top,panelW,panelH,gridX,gridY,gridW,gridH,columns,rows,detailX,detailW;
    private int scroll,locationScroll,category,sortIndex,dropdownScroll;
    private boolean sourceOpen,sortOpen,recipeTab,recipeSearch;
    private final Deque<String> recipePath=new ArrayDeque<>();
    private final Set<String> expandedTreeRows=new HashSet<>();
    private int recipeIndex;
    private RecipeView recipeView=RecipeView.TREE;
    private ItemStack hoveredRecipeStack=ItemStack.EMPTY;
    private Group selected;
    private int pointerX,pointerY,pressedX=-1,pressedY=-1;
    private long pressedUntil;

    ItemSearchScreen(Screen previous) { this(previous,null); }
    private ItemSearchScreen(Screen previous,ItemSearchData.Entry initialRecipe) {
        super(Component.literal("Item Search"));this.previous=previous;this.initialRecipe=initialRecipe;
    }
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
        search.setHint(Component.literal(initialRecipe==null?"Search items or locations...":"Search all recipes..."));
        search.setResponder(s->{scroll=0;selected=null;filter();});
        addRenderableWidget(search);
        transferAmount=new EditBox(font,0,0,70,18,Component.literal("Amount"));
        transferAmount.setMaxLength(9);
        transferAmount.setValue("1");
        transferAmount.setVisible(false);
        addRenderableWidget(transferAmount);
        sources=List.of(ItemSearchData.Source.values());
        category=UnsClient.STATS.flag("itemSearchSpecificSources",false)?1:0;
        sortIndex=UnsClient.STATS.option("itemSearchSort",Sort.MOST_ITEMS.ordinal(),Sort.values().length);
        all=ItemSearchData.collect(minecraft);
        if(initialRecipe!=null) {
            selected=new Group(initialRecipe);
            selected.count=Math.max(1,initialRecipe.count());
            recipeTargetCount=1;
            recipeSearch=true;recipeTab=true;
        }
        filter();
        setInitialFocus(search);
    }

    private void filter() {
        String query=search==null?"":search.getValue().strip().toLowerCase(Locale.ROOT);
        Map<Integer,List<Group>> buckets=new HashMap<>();
        List<Group> groups=new ArrayList<>();
        boolean bazaar=UnsClient.STATS.flag("itemSearchBazaar",false);
        if(recipeSearch) {
            if(recipeCatalog.isEmpty()) buildRecipeCatalog();
            for(Group group:recipeCatalog)
                if(query.isEmpty()||group.name.toLowerCase(Locale.ROOT).contains(query)) groups.add(group);
            sortGroups(groups);
            return;
        }
        for(var entry:all) {
            if(category==1 && !sourceSelected(entry.source())) continue;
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
        sortGroups(groups);
    }

    private void sortGroups(List<Group> groups) {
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

    private void buildRecipeCatalog() {
        List<Group> items=new ArrayList<>();
        for(String id:ItemData.INSTANCE.getData().keySet()) {
            if(RecipeBrowserData.recipes(id).isEmpty()) continue;
            ItemStack stack=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
            if(stack.isEmpty()) continue;
            ItemSearchData.Entry entry=new ItemSearchData.Entry(stack,SackValues.clean(stack.getHoverName().getString()),1,
                ItemSearchData.Source.INVENTORY,"Recipe",null);
            Group group=new Group(entry);
            group.count=1;
            Float price=ItemData.INSTANCE.getNpcSellPrice(id);
            if(price!=null&&price>=0) {group.unitPrice=price;group.priced=true;}
            items.add(group);
        }
        recipeCatalog=List.copyOf(items);
    }
    private int maxScroll() { return Math.max(0,(filtered.size()+columns-1)/columns-rows); }
    private int sourceX() { return left+148; }
    private int sourceW() { return Math.min(118,(panelW-175)/2); }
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
    private void itemLabel(GuiGraphicsExtractor g,Component text,int x,int y,int max) {
        if(max<=0) return;
        var lines=font.split(text,max);
        if(!lines.isEmpty()) g.text(font,lines.getFirst(),x,y,0xffffffff,false);
    }
    private int trackButtonX() {
        int titleX=recipePaneX()+(recipePath.isEmpty()?30:108);
        ItemStack stack=recipeItemStack();
        int textWidth=stack.isEmpty()?font.width(recipeItemId()):font.width(stack.getHoverName());
        int right=recipePaneX()+recipePaneW()-(recipeTab&&!recipeSearch?144:66);
        return Math.max(recipePaneX()+8,Math.min(titleX+textWidth+12,right));
    }
    private int terminalDesign() {return UnsClient.STATS.option("itemTerminalDesign",0,3);}
    private boolean minecraftStyle() {return terminalDesign()==0;}
    private int tint(int color) {
        if(terminalDesign()!=0) return switch(color) {
            case 0xf20c1019 -> terminalDesign()==2?0x7014171b:0xff303030;
            case 0xff151522,0xff171923 -> terminalDesign()==2?0x40101216:0xff242424;
            case 0xff242332,0xff252331,0xff252230,0xff272331,0xff292431 -> terminalDesign()==2?0x55303030:0xff383838;
            case 0xff493047,0xff5a3457,0xff4a304b -> 0x99708070;
            case 0xff443447,0xff3c3040,0xff523752 -> 0x99606060;
            default -> color;
        };
        if(!minecraftStyle()) return color;
        return switch(color) {
            case 0xf20c1019 -> 0xffc6c6c6;
            case 0xff151522,0xff171923 -> 0xffa0a0a0;
            case 0xff242332,0xff252331,0xff252230,0xff272331,0xff292431 -> 0xff8b8b8b;
            case 0xff493047,0xff5a3457,0xff4a304b -> 0xff668866;
            case 0xff443447,0xff3c3040,0xff523752 -> 0xffaaaaaa;
            case 0xfff2f1f8,0xffb4bac8,0xffaab2c7,0xff929bb0,0xffaeb1c0,0xffd7d9e1 -> 0xff303030;
            default -> color;
        };
    }
    private void control(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean active) {
        boolean hover=inside(pointerX,pointerY,x,y,w,h) && !sourceOpen && !sortOpen;
        boolean pressed=System.currentTimeMillis()<pressedUntil && inside(pressedX,pressedY,x,y,w,h);
        int face=minecraftStyle()?(pressed?0xff707070:hover?0xffa2afbd:active?0xff718c71:0xff909090)
            :(pressed?0xff35263f:hover?0xff51405f:active?0xff493c56:0xff2b2937);
        g.fill(x,y,x+w,y+h,0xff161616);
        g.fill(x+1,y+1,x+w-1,y+h-1,face);
        int light=minecraftStyle()?0xffeeeeee:0xff78678e,dark=minecraftStyle()?0xff454545:0xff16141e;
        g.fill(x+1,y+1,x+w-1,y+2,pressed?dark:light);
        g.fill(x+1,y+1,x+2,y+h-1,pressed?dark:light);
        g.fill(x+1,y+h-2,x+w-1,y+h-1,pressed?light:dark);
        g.fill(x+w-2,y+1,x+w-1,y+h-1,pressed?light:dark);
    }
    private void button(GuiGraphicsExtractor g,int x,int y,int w,String text,boolean open) {
        control(g,x,y,w,20,open);
        label(g,text,x+6,y+6,w-20,minecraftStyle()?0xffffffff:0xffffc0ea);
        // Draw the dropdown arrow as geometry so it does not depend on font glyphs.
        for(int i=0;i<4;i++) {
            int yy=open?y+10-i:y+8+i;
            g.fill(x+w-15+i,yy,x+w-13+i,yy+1,0xffeeeeee);
            g.fill(x+w-8-i,yy,x+w-6-i,yy+1,0xffeeeeee);
        }
    }
    private void modeTab(GuiGraphicsExtractor g,int x,int y,int w,String text,boolean active) {
        control(g,x,y,w,20,active);
        label(g,text,x+7,y+6,w-12,active?(minecraftStyle()?0xffffff80:Ui.ACCENT):0xffeeeeee);
    }
    private void setRecipeMode(boolean value) {
        if(recipeSearch==value) return;
        recipeSearch=value;sourceOpen=false;sortOpen=false;selected=null;recipeTab=false;
        search.setHint(Component.literal(value?"Search all recipes...":"Search items or locations..."));
        recipePath.clear();locationScroll=0;scroll=0;filter();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        pointerX=mx;pointerY=my;
        hoveredRecipeStack=ItemStack.EMPTY;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        g.fill(0,0,width,height,0xb0070910);
        g.fill(left,top,left+panelW,top+panelH,tint(0xf20c1019));
        g.fill(left,top,left+panelW,top+2,Ui.ACCENT);
        g.text(font,Component.literal(recipeSearch?"ITEM RECIPES":"ITEM SEARCH").withStyle(net.minecraft.ChatFormatting.BOLD),left+10,top+11,Ui.ACCENT,false);
        g.text(font,"×",left+panelW-18,top+10,tint(0xffd7d9e1),false);
        modeTab(g,left+10,top+57,62,"Items",!recipeSearch);
        modeTab(g,left+75,top+57,68,"Recipes",recipeSearch);
        if(!recipeSearch) button(g,sourceX(),top+57,sourceW(),category==0?"All Sources":"Specific",sourceOpen);
        button(g,sortX(),top+57,sortW(),Sort.values()[sortIndex].label,sortOpen);
        int recipeButtonX=sortX()+sortW()+5;
        int recipeButtonW=left+panelW-10-recipeButtonX;
        Group hovered=null;
        boolean recipeOpen=(recipeSearch||recipeTab)&&selected!=null;
        if(!recipeOpen) {
        g.fill(gridX-2,gridY-2,gridX+columns*CELL+2,top+panelH-25,tint(0xff151522));
        for(int row=0;row<rows;row++) for(int col=0;col<columns;col++) {
            int index=(scroll+row)*columns+col;
            int x=gridX+col*CELL,y=gridY+row*CELL;
            g.fill(x,y,x+CELL-1,y+CELL-1,tint(0xff242332));
            if(index>=filtered.size()) continue;
            Group item=filtered.get(index);
            // Recipe search results still need their own hover tooltips until a recipe is open.
            // The selected recipe pane has separate ingredient hover handling below.
            boolean hover=!recipeTab && inside(mx,my,x,y,CELL-1,CELL-1) && !sourceOpen && !sortOpen;
            if(item==selected || hover) g.fill(x,y,x+CELL-1,y+CELL-1,item==selected?tint(0xff5a3457):tint(0xff443447));
            g.item(item.stack,x+4,y+3);
            if(item.count>1) {
                String count=item.count>=1_000?String.format(Locale.US,"%.1fk",item.count/1_000.0):number(item.count);
                if(font.width(count)>CELL-3) count=String.format(Locale.US,"%.0fk",item.count/1_000.0);
                int countWidth=font.width(count);
                g.text(font,count,x+CELL-2-countWidth,y+CELL-10,tint(0xffffffff),false);
            }
            if(hover) hovered=item;
        }
        if(filtered.isEmpty()) label(g,all.isEmpty()?"Open storage to sync items.":"No matching items.",gridX+4,gridY+8,gridW-8,tint(0xffaab2c7));
        g.fill(detailX,gridY-2,left+panelW-10,top+panelH-25,tint(0xff171923));
        if(selected==null) {
            transferAmount.setVisible(false);
            label(g,"SELECT AN ITEM",detailX+8,gridY+8,detailW-16,Ui.ACCENT);
            label(g,"Click an item to see",detailX+8,gridY+25,detailW-16,tint(0xffb4bac8));
            label(g,"where it is stored.",detailX+8,gridY+37,detailW-16,tint(0xffb4bac8));
        } else {
            g.item(selected.stack,detailX+8,gridY+7);
            itemLabel(g,selected.stack.getHoverName(),detailX+29,gridY+7,detailW-37);
            label(g,number(selected.count)+" items",detailX+29,gridY+18,detailW-37,tint(0xffb4bac8));
            String price=selected.priced?shortNumber(selected.value())+" coins":"Price unavailable";
            label(g,price,detailX+8,gridY+31,detailW-16,tint(0xffffd78c));
            label(g,UnsClient.STATS.flag("itemSearchBazaar",false)?"BAZAAR VALUE":"NPC SELL VALUE",detailX+8,gridY+43,detailW-16,tint(0xffaab2c7));
            if(recipeSearch) {
                transferAmount.setVisible(false);
            } else {
            int tabY=gridY+59;
            g.fill(detailX+5,tabY,detailX+detailW-5,tabY+18,tint(0xff252331));
            g.fill(detailX+6+(recipeTab?70:0),tabY+1,detailX+75+(recipeTab?70:0),tabY+17,tint(0xff493047));
            label(g,"Locations",detailX+10,tabY+5,64,recipeTab?tint(0xffaeb1c0):Ui.ACCENT);
            label(g,"Recipe",detailX+79,tabY+5,detailW-88,recipeTab?Ui.ACCENT:tint(0xffaeb1c0));
            transferAmount.setVisible(!recipeTab&&hasSackSource(selected));
            if(!recipeTab) {
                boolean transfer=hasSackSource(selected);
                int transferY=gridY+gridH-39;
                int slots=Math.max(0,(gridH-(transfer?150:100))/LINE);
                for(int i=0;i<slots && i+locationScroll<selected.locations.size();i++) {
                    var e=selected.locations.get(i+locationScroll);
                    int y=gridY+81+i*LINE;
                    if(inside(mx,my,detailX+4,y,detailW-8,LINE)) g.fill(detailX+4,y,detailX+detailW-4,y+LINE,tint(0xff3c3040));
                    label(g,e.location(),detailX+8,y+1,detailW-16,tint(0xfff2f1f8));
                    label(g,number(e.count())+(e.command()!=null || e.source()==ItemSearchData.Source.CHESTS?"  ›":""),detailX+8,y+11,detailW-16,tint(0xffb4bac8));
                }
                if(transfer) {
                    int amountX=detailX+8,amountY=transferY+17;
                    transferAmount.setX(amountX);transferAmount.setY(amountY);
                    transferAmount.setWidth(67);transferAmount.setHeight(18);
                    g.fill(detailX+5,transferY-2,detailX+detailW-5,transferY+39,tint(0xff252331));
                    label(g,"Transfer to inventory?",detailX+9,transferY+2,detailW-18,Ui.ACCENT);
                    control(g,amountX+72,amountY,detailW-88,18,false);
                    label(g,"Take",amountX+82,amountY+5,detailW-105,tint(0xffffffff));
                }
            }
            }
        }
        }
        if(recipeOpen) {
            transferAmount.setVisible(false);
            g.fill(left+8,recipePaneY()-2,left+panelW-8,
                recipePaneY()+recipePaneH(),tint(0xff171923));
            g.enableScissor(left+8,recipePaneY()-2,left+panelW-8,top+panelH-25);
            drawRecipe(g,mx,my);
            g.disableScissor();
        }
        String footer=filtered.size()+(recipeSearch?" recipes · ":" items · ")+(UnsClient.STATS.flag("itemSearchBazaar",false)?"Bazaar":"NPC sell")+" · Scroll to browse";
        label(g,footer,left+10,top+panelH-12,panelW-150,tint(0xff929bb0));
        label(g,"UNS ME Terminal",left+panelW-135,top+panelH-12,125,Ui.ACCENT);
        super.extractRenderState(g,mx,my,delta);
        if(sourceOpen) {
            g.nextStratum();
            dropdown(g,sourceX(),top+77,sourceW(),sourceLabels(),category,mx,my);
        } else if(sortOpen) {
            g.nextStratum();
            dropdown(g,sortX(),top+77,sortW(),Arrays.stream(Sort.values()).map(s->s.label).toList(),sortIndex,mx,my);
        } else if(hovered!=null&&!((recipeSearch||recipeTab)&&selected!=null)) {
            // The result grid can sit behind the recipe pane. Only use its hover when
            // the recipe pane is closed, otherwise it can replace the ingredient hover.
            hoveredRecipeStack=hovered.stack.copy();
        }
        // Minecraft renders this as its own tooltip window, separate from the terminal.
        // Use one immutable-for-this-frame snapshot so recipe navigation cannot leave a
        // previous ingredient's tooltip attached to the current mouse position.
        if(!hoveredRecipeStack.isEmpty()) g.setTooltipForNextFrame(font,hoveredRecipeStack.copy(),mx,my);
    }

    private String recipeItemId() {
        return recipePath.isEmpty()?SackValues.id(selected.stack):recipePath.peekLast();
    }

    private boolean hasSackSource(Group group) {
        return !recipeSearch&&group.locations.stream().anyMatch(e->e.source()==ItemSearchData.Source.SACKS);
    }

    private void transferSelectedItem() {
        if(selected==null||minecraft.getConnection()==null||!SkyblockContext.onSkyblock(minecraft)) return;
        String id=SackValues.id(selected.stack),amount=transferAmount.getValue().strip();
        if(id.isBlank()||!amount.matches("[1-9][0-9]{0,8}")) return;
        minecraft.getConnection().sendCommand("gfs "+id+" "+amount);
    }

    private void drawRecipe(GuiGraphicsExtractor g,int mx,int my) {
        pointerX=mx;pointerY=my;
        hoveredRecipeStack=ItemStack.EMPTY;
        int px=recipePaneX(),py=recipePaneY(),pw=recipePaneW(),ph=recipePaneH();
        String id=recipeItemId();
        ItemStack output=recipeItemStack();
        List<RecipeBrowserData.Recipe> recipes=RecipeBrowserData.recipes(id);
        String title=output.isEmpty()?id.replace('_',' '):SackValues.clean(output.getHoverName().getString());
        int iconX=px+8,titleX=px+30;
        if(!recipePath.isEmpty()) {
            control(g,px+6,py+4,72,19,false);
            label(g,"‹ Back",px+12,py+9,60,Ui.ACCENT);
            iconX=px+86;titleX=px+108;
        }
        if(!output.isEmpty()) g.item(output,iconX,py+5);
        if(recipeTab&&!recipeSearch) {
            control(g,px+pw-76,py+4,68,19,false);
            label(g,"‹ Locations",px+pw-71,py+9,58,Ui.ACCENT);
        }
        int trackX=trackButtonX();
        control(g,trackX,py+4,58,19,false);
        label(g,"Track",trackX+8,py+9,48,tint(0xff80ff80));
        itemLabel(g,output.isEmpty()?Component.literal(title):output.getHoverName(),titleX,py+9,Math.max(0,trackX-titleX-8));

        int typeY=py+28;
        if(recipes.size()>1) {
            int each=Math.max(1,(pw-16)/recipes.size());
            for(int i=0;i<recipes.size();i++) {
                int x=px+8+i*each;
                g.fill(x,typeY,x+each-3,typeY+18,i==recipeIndex?tint(0xff493047):tint(0xff252331));
                label(g,recipes.get(i).type(),x+5,typeY+5,each-11,i==recipeIndex?Ui.ACCENT:tint(0xffb4bac8));
            }
        } else {
            g.fill(px+8,typeY,px+pw-8,typeY+18,tint(0xff252331));
            label(g,recipes.isEmpty()?"NO RECIPE FOUND":recipes.get(0).type().toUpperCase(Locale.ROOT)+" RECIPE",
                px+14,typeY+5,pw-28,Ui.ACCENT);
        }

        int viewY=py+50;
        int half=Math.max(1,(pw-21)/2);
        control(g,px+8,viewY,half,18,recipeView==RecipeView.TREE);
        control(g,px+13+half,viewY,half,18,recipeView==RecipeView.CRAFTING);
        label(g,"Tree",px+15,viewY+5,half-12,recipeView==RecipeView.TREE?Ui.ACCENT:tint(0xffb4bac8));
        label(g,"Crafting",px+20+half,viewY+5,half-12,recipeView==RecipeView.CRAFTING?Ui.ACCENT:tint(0xffb4bac8));
        int contentY=py+76;
        if(recipes.isEmpty()) {
            label(g,"No crafting or Forge recipe is available for this item.",px+10,contentY,pw-20,tint(0xffb4bac8));
            return;
        }
        if(recipeIndex>=recipes.size()) recipeIndex=0;
        RecipeBrowserData.Recipe recipe=recipes.get(recipeIndex);
        if(recipe.seconds()>0) {
            label(g,"Forge time: "+(recipe.seconds()/3600)+"h "+((recipe.seconds()%3600)/60)+"m",px+10,contentY,pw-20,tint(0xffffd78c));
            contentY+=16;
        }
        if(recipeView==RecipeView.TREE) drawRecipeTree(g,mx,my,px,contentY,pw,ph-(contentY-py),id,recipe,output);
        else drawCraftingGrid(g,mx,my,px,contentY,pw,recipe,output);
    }

    private int recipePaneX() { return left+10; }
    private int recipePaneY() { return gridY; }
    private int recipePaneW() { return panelW-20; }
    private int recipePaneH() { return gridH; }
    private ItemStack recipeItemStack() {
        return recipePath.isEmpty()?selected.stack:SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(recipePath.peekLast());
    }

    private void drawCraftingGrid(GuiGraphicsExtractor g,int mx,int my,int px,int y,int pw,
                                  RecipeBrowserData.Recipe recipe,ItemStack output) {
        int cell=craftingCell(pw),gap=3,arrow=14;
        int total=cell*4+gap*3+arrow;
        int x=px+(pw-total)/2;
        List<RecipeBrowserData.Ingredient> ingredients=recipe.ingredients();
        for(int i=0;i<9;i++) {
            int cx=x+(i%3)*(cell+gap),cy=y+8+(i/3)*(cell+gap);
            g.fill(cx,cy,cx+cell,cy+cell,tint(0xff252331));
            if(i<ingredients.size()) {
                var ingredient=ingredients.get(i);
                ItemStack source=ingredientStack(ingredient);
                if(!source.isEmpty()) {
                    ItemStack shown=source.copy();
                    shown.setCount(Math.max(1,ingredient.count()));
                    g.item(shown,cx+(cell-16)/2,cy+(cell-16)/2);
                    if(ingredient.count()>1) recipeSlotCount(g,ingredient.count(),cx,cy,cell);
                    if(inside(mx,my,cx,cy,cell,cell)) hoveredRecipeStack=shown.copy();
                } else if(!ingredient.id().isBlank()) label(g,ingredient.id().replace('_',' '),cx+2,cy+cell/2-3,cell-5,tint(0xffe8e6ef));
            }
        }
        int outputX=x+cell*3+gap*3+arrow,outputY=y+8+cell+gap;
        g.text(font,"➜",x+cell*3+gap*2,outputY+(cell-font.lineHeight)/2,Ui.ACCENT,false);
        if(!output.isEmpty()) {
            g.fill(outputX,outputY,outputX+cell,outputY+cell,tint(0xff32263a));
            g.item(output,outputX+(cell-16)/2,outputY+(cell-16)/2);
            recipeSlotCount(g,recipe.outputCount(),outputX,outputY,cell);
            if(inside(mx,my,outputX,outputY,cell,cell)) {
                hoveredRecipeStack=output.copy();hoveredRecipeStack.setCount(recipe.outputCount());
            }
        }
        label(g,"Click an ingredient to inspect its recipe.",px+10,y+cell*3+gap*2+16,pw-20,tint(0xffaab2c7));
    }

    private int craftingCell(int paneWidth) { return Math.clamp((paneWidth-23)/4,18,38); }

    private void recipeSlotCount(GuiGraphicsExtractor g,long amount,int x,int y,int cell) {
        String text=number(amount);
        float scale=Math.min(1f,(cell-4f)/Math.max(1,font.width(text)));
        int width=Math.round(font.width(text)*scale),height=Math.round(font.lineHeight*scale);
        var pose=g.pose();pose.pushMatrix();
        pose.translate(x+cell-width-2,y+cell-height-2);pose.scale(scale,scale);
        g.text(font,text,0,0,0xffffffff,true);
        pose.popMatrix();
    }

    private ItemStack ingredientStack(RecipeBrowserData.Ingredient ingredient) {
        if(!ingredient.stack().isEmpty()) return ingredient.stack();
        return ingredient.id().isBlank()?ItemStack.EMPTY:SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(ingredient.id());
    }

    private void drawRecipeTree(GuiGraphicsExtractor g,int mx,int my,int px,int y,int pw,int ph,
                                String id,RecipeBrowserData.Recipe recipe,ItemStack output) {
        List<TreeRow> tree=new ArrayList<>();
        Set<String> ancestors=new HashSet<>();ancestors.add(id);
        appendTree(tree,"root:"+id,0,recipe,ancestors,recipeTargetCount);
        int rowHeight=TREE_ROW_HEIGHT,visible=Math.max(1,(ph-TREE_ROW_START-16)/rowHeight);
        int max=Math.max(0,tree.size()-visible);
        locationScroll=Math.clamp(locationScroll,0,max);
        int rootY=y+3;
        if(!output.isEmpty()) {
            g.item(output,px+8,rootY);
            itemLabel(g,Component.literal(number(recipe.batches(recipeTargetCount)*recipe.outputCount())+"× ").append(output.getHoverName()),px+30,rootY+4,pw-40);
            if(inside(mx,my,px+7,rootY,pw-14,18)) hoveredRecipeStack=output.copy();
        }
        for(int i=0;i<Math.min(visible,tree.size()-locationScroll);i++) {
            TreeRow node=tree.get(i+locationScroll);
            int rowY=y+TREE_ROW_START+i*rowHeight,x=px+10+node.depth()*20;
            int endX=px+pw-8;
            g.fill(x,rowY+2,x+1,rowY+18,tint(0xff6e7785));
            g.fill(x,rowY+17,Math.min(endX,x+13),rowY+18,tint(0xff6e7785));
            ItemStack stack=ingredientStack(node.ingredient());
            if(!stack.isEmpty()) g.item(stack,x+13,rowY+2);
            String itemName=stack.isEmpty()?(node.ingredient().id().isBlank()?node.ingredient().type():node.ingredient().id()).replace('_',' '):SackValues.clean(stack.getHoverName().getString());
            String text=number(node.count())+"× "+itemName;
            int textX=x+34;
            if(inside(mx,my,textX-3,rowY,endX-textX+2,20)) {
                g.fill(textX-3,rowY,endX,rowY+20,0x443c3040);
                if(!stack.isEmpty()) {
                    hoveredRecipeStack=stack.copy();
                    hoveredRecipeStack.setCount((int)Math.clamp(node.count(),1,Integer.MAX_VALUE));
                }
            }
            int actionWidth=node.expandable()?34:0;
            Component styled=Component.literal(node.count()==1?"":number(node.count())+"× ")
                .append(stack.isEmpty()?Component.literal(itemName):stack.getHoverName());
            itemLabel(g,styled,textX,rowY+5,endX-textX-actionWidth);
            if(node.expandable()) label(g,node.expanded()?"[−]":"[+]",endX-actionWidth,rowY+5,actionWidth,Ui.ACCENT);
            if(!stack.isEmpty()&&inside(mx,my,x+12,rowY+1,18,18)) {
                hoveredRecipeStack=stack.copy();
                hoveredRecipeStack.setCount((int)Math.clamp(node.count(),1,Integer.MAX_VALUE));
            }
        }
        if(tree.size()>visible) label(g,"Scroll to view more ingredients",px+8,y+ph-13,pw-16,tint(0xff969caf));
    }

    private void appendTree(List<TreeRow> rows,String parent,int depth,RecipeBrowserData.Recipe recipe,
                            Set<String> ancestors,long parentCount) {
        List<RecipeBrowserData.Ingredient> ingredients=aggregateIngredients(recipe.ingredients());
        long batches=recipe.batches(parentCount);
        for(int i=0;i<ingredients.size();i++) {
            RecipeBrowserData.Ingredient ingredient=ingredients.get(i);
            if("empty".equalsIgnoreCase(ingredient.type())) continue;
            String path=parent+"/"+i;
            long count=ingredient.count()>0&&batches>Long.MAX_VALUE/ingredient.count()
                ?Long.MAX_VALUE:batches*ingredient.count();
            List<RecipeBrowserData.Recipe> childRecipes=ingredient.id().isBlank()?List.of():RecipeBrowserData.recipes(ingredient.id());
            boolean expandable=depth<6 && !childRecipes.isEmpty()
                && canExpandRecipe(ingredient.id(),childRecipes.getFirst(),ancestors);
            boolean expanded=expandedTreeRows.contains(path)&&expandable;
            rows.add(new TreeRow(path,ingredient,count,depth,expandable,expanded));
            if(expanded) {
                Set<String> next=new HashSet<>(ancestors);next.add(ingredient.id());
                appendTree(rows,path,depth+1,childRecipes.get(0),next,count);
            }
        }
    }

    private static boolean canExpandRecipe(String id,RecipeBrowserData.Recipe recipe,Set<String> ancestors) {
        Set<String> blocked=new HashSet<>();
        for(String ancestor:ancestors) blocked.add(ancestor.replace('-',':'));
        String item=id.replace('-',':');
        if(blocked.contains(item)) return false;
        blocked.add(item);
        boolean hasItems=false;
        for(var ingredient:recipe.ingredients()) {
            if(ingredient.id().isBlank()) continue;
            hasItems=true;
            if(blocked.contains(ingredient.id().replace('-',':'))) return false;
        }
        return hasItems;
    }

    /** Tree view summarizes repeated crafting slots into one total per ingredient. */
    private List<RecipeBrowserData.Ingredient> aggregateIngredients(List<RecipeBrowserData.Ingredient> ingredients) {
        Map<String,RecipeBrowserData.Ingredient> combined=new LinkedHashMap<>();
        for(RecipeBrowserData.Ingredient ingredient:ingredients) {
            if("empty".equalsIgnoreCase(ingredient.type())) continue;
            String key=ingredient.id().isBlank()
                ?ingredient.type()+":"+ingredient.stack().hashCode()
                :ingredient.type()+":"+ingredient.id();
            RecipeBrowserData.Ingredient previous=combined.get(key);
            if(previous==null) combined.put(key,ingredient);
            else {
                int count=(int)Math.min(Integer.MAX_VALUE,(long)previous.count()+ingredient.count());
                combined.put(key,new RecipeBrowserData.Ingredient(previous.id(),previous.stack(),count,previous.type()));
            }
        }
        return List.copyOf(combined.values());
    }
    private List<String> sourceLabels() {
        List<String> result=new ArrayList<>();result.add("All Sources");result.add("Specific");
        for(var source:sources) result.add(source.label);
        return result;
    }
    private boolean sourceSelected(ItemSearchData.Source source) {
        return source.enabled() && UnsClient.STATS.flag("itemSearchSelected."+source.name(),true);
    }
    private void dropdown(GuiGraphicsExtractor g,int x,int y,int w,List<String> labels,int current,int mx,int my) {
        int shown=Math.min(dropdownRows(),labels.size()-dropdownScroll);
        boolean light=minecraftStyle();
        g.fill(x-1,y-1,x+w+1,y+shown*LINE+1,light?0xff555555:0xff777080);
        for(int i=0;i<shown;i++) {
            int index=i+dropdownScroll,rowY=y+i*LINE;
            boolean hover=inside(mx,my,x,rowY,w,LINE);
            // Popups remain readable over glass and render above the deferred item layer.
            g.fill(x,rowY,x+w,rowY+LINE,light?(hover?0xffaaaaaa:0xffc6c6c6):(hover?0xff41434e:0xff20232b));
            boolean sourceRow=sourceOpen && index>=2;
            boolean checked=sourceRow && sourceSelected(sources.get(index-2));
            int text=sourceRow?(checked?(light?0xff147329:0xff55ff55):(light?0xff555555:0xffb5b9c5))
                :index==current?(light?0xff623d99:Ui.ACCENT):(light?0xff303030:0xffeeeeee);
            if(sourceRow) {
                g.fill(x+6,rowY+6,x+14,rowY+14,light?0xff666666:0xff858c9c);
                g.fill(x+7,rowY+7,x+13,rowY+13,light?0xffdedede:0xff101319);
                if(checked) {
                    g.fill(x+7,rowY+9,x+9,rowY+12,text);g.fill(x+9,rowY+11,x+11,rowY+13,text);
                    g.fill(x+10,rowY+8,x+12,rowY+12,text);
                }
            }
            label(g,labels.get(index),x+(sourceRow?19:6),rowY+6,w-(sourceRow?25:12),text);
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        if(e.button()!=InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(e,doubleClick);
        pressedX=(int)e.x();pressedY=(int)e.y();pressedUntil=System.currentTimeMillis()+170;
        double x=e.x(),y=e.y();
        if(x>=left+panelW-27 && x<left+panelW && y>=top && y<top+27) {onClose();return true;}
        if(sourceOpen || sortOpen) {
            int dx=sourceOpen?sourceX():sortX(),dw=sourceOpen?sourceW():sortW();
            int n=sourceOpen?sources.size()+2:Sort.values().length;
            if(inside(x,y,dx,top+77,dw,Math.min(n-dropdownScroll,dropdownRows())*LINE)) {
                int index=dropdownScroll+(int)((y-top-77)/LINE);
                if(sourceOpen) {
                    if(index<2) category=index;
                    else {
                        category=1;
                        var source=sources.get(index-2);boolean checked=sourceSelected(source);
                        UnsClient.STATS.setFlag("itemSearchSelected."+source.name(),!checked);
                        if(!checked && !source.enabled()) {
                            UnsClient.STATS.setFlag("itemSearch."+source.name(),true);
                            all=ItemSearchData.collect(minecraft);
                        }
                    }
                    UnsClient.STATS.setFlag("itemSearchSpecificSources",category==1);UnsClient.STATS.save();
                }
                else {sortIndex=index;UnsClient.STATS.setOption("itemSearchSort",index);}
                scroll=0;locationScroll=0;selected=null;filter();
                if(sourceOpen) return true; // Keep all choices visible while selecting sources.
            }
            sourceOpen=false;sortOpen=false;
            return true;
        }
        if(inside(x,y,left+10,top+57,62,20)) {setRecipeMode(false);return true;}
        if(inside(x,y,left+75,top+57,68,20)) {setRecipeMode(true);return true;}
        if(!recipeSearch&&inside(x,y,sourceX(),top+57,sourceW(),20)) {dropdownScroll=0;sourceOpen=true;return true;}
        if(inside(x,y,sortX(),top+57,sortW(),20)) {dropdownScroll=0;sortOpen=true;return true;}
        if(!(recipeSearch&&selected!=null)&&!recipeTab&&inside(x,y,gridX,gridY,columns*CELL,rows*CELL)) {
            int col=(int)(x-gridX)/CELL,row=(int)(y-gridY)/CELL;
            int index=(scroll+row)*columns+col;
            if(index<filtered.size()) {
                Group clicked=filtered.get(index);
                boolean open=doubleClick && selected==clicked && !recipeSearch
                    && UnsClient.STATS.flag("itemSearchDoubleClickOpen",true);
                selected=clicked;locationScroll=0;recipeTab=recipeSearch;recipePath.clear();recipeIndex=0;
                if(open) openLargestLocation(clicked);
            }
            return true;
        }
        if(selected!=null && !recipeSearch && !recipeTab && inside(x,y,detailX+5,gridY+59,detailW-10,18)) {
            recipeTab=x>=detailX+75;
            if(recipeTab) recipeTargetCount=1;
            locationScroll=0;recipePath.clear();recipeIndex=0;
            return true;
        }
        if(selected!=null && (recipeTab||recipeSearch) && inside(x,y,recipePaneX(),recipePaneY(),recipePaneW(),recipePaneH())) {
            int px=recipePaneX(),py=recipePaneY(),pw=recipePaneW(),ph=recipePaneH();
            if(inside(x,y,trackButtonX(),py+4,58,19)) {
                CraftHelper.track(recipeItemId(),1,recipeIndex);
                if(minecraft.player!=null) minecraft.player.sendSystemMessage(ChatMessages.message("Recipe tracked. Open your inventory to see ingredients."));
                return true;
            }
            if(recipeTab&&!recipeSearch&&inside(x,y,px+pw-76,py+4,68,19)) {
                recipeTab=false;locationScroll=0;return true;
            }
            if(!recipePath.isEmpty()&&inside(x,y,px+6,py+4,72,19)) {
                recipePath.removeLast();recipeIndex=0;locationScroll=0;return true;
            }
            List<RecipeBrowserData.Recipe> recipes=RecipeBrowserData.recipes(recipeItemId());
            if(recipes.size()>1&&inside(x,y,px+5,py+28,pw-10,18)) {
                int each=Math.max(1,(pw-16)/recipes.size());
                recipeIndex=Math.clamp((int)(x-(px+8))/each,0,recipes.size()-1);
                locationScroll=0;return true;
            }
            int viewY=py+50,half=Math.max(1,(pw-21)/2);
            if(inside(x,y,px+8,viewY,half*2+5,18)) {
                recipeView=x<px+8+half?RecipeView.TREE:RecipeView.CRAFTING;locationScroll=0;return true;
            }
            if(recipes.isEmpty()) return true;
            RecipeBrowserData.Recipe recipe=recipes.get(Math.min(recipeIndex,recipes.size()-1));
            int contentY=py+76+(recipe.seconds()>0?16:0);
            if(recipeView==RecipeView.TREE) {
                List<TreeRow> tree=new ArrayList<>();Set<String> ancestors=new HashSet<>();ancestors.add(recipeItemId());
                appendTree(tree,"root:"+recipeItemId(),0,recipe,ancestors,recipeTargetCount);
                int visible=Math.max(1,(ph-(contentY-py)-TREE_ROW_START-16)/TREE_ROW_HEIGHT);
                int index=locationScroll+(int)(y-(contentY+TREE_ROW_START))/TREE_ROW_HEIGHT;
                if(y>=contentY+TREE_ROW_START&&index>=0&&index<tree.size()&&index<locationScroll+visible) {
                    TreeRow row=tree.get(index);
                    if(row.expandable()&&x>=px+pw-42) {
                        if(row.expanded()) expandedTreeRows.remove(row.path());else expandedTreeRows.add(row.path());
                        return true;
                    }
                    if(!row.ingredient().id().isBlank()) {
                        openRecipeIngredient(row.ingredient(),row.count());
                        return true;
                    }
                }
            } else {
                int cell=craftingCell(pw),gap=3,arrow=14;
                int total=cell*4+gap*3+arrow,x0=px+(pw-total)/2,y0=contentY+8;
                for(int i=0;i<Math.min(9,recipe.ingredients().size());i++) {
                    int cx=x0+(i%3)*(cell+gap),cy=y0+(i/3)*(cell+gap);
                    if(inside(x,y,cx,cy,cell,cell)) {
                        var ingredient=recipe.ingredients().get(i);
                        long required=Math.max(1,ingredient.count());
                        openRecipeIngredient(ingredient,required);
                        return true;
                    }
                }
            }
            return true;
        }
        if(selected!=null && !recipeTab && hasSackSource(selected)) {
            int transferY=gridY+gridH-39;
            int amountX=detailX+8,amountY=transferY+17;
            if(inside(x,y,amountX+72,amountY,detailW-80,18)) {transferSelectedItem();return true;}
        }
        if(selected!=null && !recipeTab && inside(x,y,detailX+4,gridY+81,detailW-8,
                Math.max(0,gridH-(hasSackSource(selected)?150:100)))) {
            int index=locationScroll+(int)(y-gridY-81)/LINE;
            if(index<selected.locations.size()) openLocation(selected.locations.get(index));
            return true;
        }
        return super.mouseClicked(e,doubleClick);
    }
    private void openLargestLocation(Group item) {
        item.locations.stream()
            .filter(entry->entry.command()!=null || entry.source()==ItemSearchData.Source.CHESTS
                || entry.source()==ItemSearchData.Source.INVENTORY)
            .max(Comparator.comparingLong(ItemSearchData.Entry::count))
            .ifPresent(entry->{
                if(entry.source()==ItemSearchData.Source.INVENTORY && minecraft.player!=null)
                    minecraft.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(minecraft.player));
                else openLocation(entry);
            });
    }
    private void openLocation(ItemSearchData.Entry entry) {
        if(entry.command()!=null&&entry.command().startsWith("sack:")&&minecraft.getConnection()!=null&&SkyblockContext.onSkyblock(minecraft)) {
            SackValueHud.openSack(entry.command().substring(5));
            minecraft.getConnection().sendCommand("sacks");
            minecraft.gui.setScreen(null);
            return;
        }
        if(entry.command()!=null && minecraft.getConnection()!=null && SkyblockContext.onSkyblock(minecraft)) {
            minecraft.getConnection().sendCommand(entry.command());
        } else if(entry.source()==ItemSearchData.Source.CHESTS) {
            ItemSearchChests.highlight(entry.location());
            minecraft.gui.setScreen(null);
        }
    }
    private void openRecipeIngredient(RecipeBrowserData.Ingredient ingredient,long count) {
        if(ingredient.id().isBlank()) return;
        ItemStack stack=ingredient.stack().isEmpty()
            ?SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(ingredient.id()):ingredient.stack().copy();
        if(stack.isEmpty()) return;
        long required=Math.max(1,count);
        var entry=new ItemSearchData.Entry(stack,SackValues.clean(stack.getHoverName().getString()),required,
            ItemSearchData.Source.INVENTORY,"Recipe",null);
        minecraft.gui.setScreen(new ItemSearchScreen(this,entry));
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(sourceOpen || sortOpen) {
            int count=sourceOpen?sources.size()+2:Sort.values().length;
            dropdownScroll=Math.clamp(dropdownScroll-(int)Math.signum(vertical),0,Math.max(0,count-dropdownRows()));
            return true;
        }
        if(selected!=null && (recipeTab||recipeSearch) && recipeView==RecipeView.TREE
                && inside(x,y,recipePaneX(),recipePaneY(),recipePaneW(),recipePaneH())) {
            var recipes=RecipeBrowserData.recipes(recipeItemId());
            if(!recipes.isEmpty()) {
                var recipe=recipes.get(Math.min(recipeIndex,recipes.size()-1));
                List<TreeRow> tree=new ArrayList<>();Set<String> ancestors=new HashSet<>();ancestors.add(recipeItemId());
                appendTree(tree,"root:"+recipeItemId(),0,recipe,ancestors,recipeTargetCount);
                int contentY=recipePaneY()+76+(recipe.seconds()>0?16:0);
                int visible=Math.max(1,(recipePaneH()-(contentY-recipePaneY())-TREE_ROW_START-16)/TREE_ROW_HEIGHT);
                locationScroll=Math.clamp(locationScroll-(int)Math.signum(vertical)*2,0,Math.max(0,tree.size()-visible));
            }
            return true;
        }
        if(selected!=null && !recipeTab && !recipeSearch && inside(x,y,detailX,gridY,detailW,gridH)) {
            int slots=Math.max(0,(gridH-(hasSackSource(selected)?150:100))/LINE);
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
