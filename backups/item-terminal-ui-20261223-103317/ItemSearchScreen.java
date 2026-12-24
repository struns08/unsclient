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
        sources=Arrays.stream(ItemSearchData.Source.values()).filter(ItemSearchData.Source::enabled).toList();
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
        ItemSearchData.Source source=category==0?null:sources.get(category-1);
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
    private void button(GuiGraphicsExtractor g,int x,int y,int w,String text,boolean open) {
        g.fill(x,y,x+w,y+20,open?0xff4a304b:0xff272331);
        label(g,text,x+6,y+6,w-20,0xffff9fe1);
        g.text(font,open?"▲":"▼",x+w-11,y+6,0xffd8b8d3,false);
    }
    private void modeTab(GuiGraphicsExtractor g,int x,int y,int w,String text,boolean active) {
        g.fill(x,y,x+w,y+20,active?0xff493047:0xff252331);
        label(g,text,x+7,y+6,w-12,active?Ui.ACCENT:0xffb4bac8);
    }
    private void setRecipeMode(boolean value) {
        if(recipeSearch==value) return;
        recipeSearch=value;sourceOpen=false;sortOpen=false;selected=null;recipeTab=false;
        search.setHint(Component.literal(value?"Search all recipes...":"Search items or locations..."));
        recipePath.clear();locationScroll=0;scroll=0;filter();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        hoveredRecipeStack=ItemStack.EMPTY;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        g.fill(0,0,width,height,0xb0070910);
        g.fill(left,top,left+panelW,top+panelH,0xf20c1019);
        g.fill(left,top,left+panelW,top+2,Ui.ACCENT);
        g.text(font,Component.literal(recipeSearch?"ITEM RECIPES":"ITEM SEARCH").withStyle(net.minecraft.ChatFormatting.BOLD),left+10,top+11,Ui.ACCENT,false);
        g.text(font,"×",left+panelW-18,top+10,0xffd7d9e1,false);
        modeTab(g,left+10,top+57,62,"Items",!recipeSearch);
        modeTab(g,left+75,top+57,68,"Recipes",recipeSearch);
        if(!recipeSearch) button(g,sourceX(),top+57,sourceW(),category==0?"All sources":sources.get(category-1).label,sourceOpen);
        button(g,sortX(),top+57,sortW(),Sort.values()[sortIndex].label,sortOpen);
        int recipeButtonX=sortX()+sortW()+5;
        int recipeButtonW=left+panelW-10-recipeButtonX;
        g.fill(gridX-2,gridY-2,gridX+columns*CELL+2,gridY+rows*CELL+2,0xff151522);
        Group hovered=null;
        for(int row=0;row<rows;row++) for(int col=0;col<columns;col++) {
            int index=(scroll+row)*columns+col;
            int x=gridX+col*CELL,y=gridY+row*CELL;
            g.fill(x,y,x+CELL-1,y+CELL-1,0xff242332);
            if(index>=filtered.size()) continue;
            Group item=filtered.get(index);
            // Recipe search results still need their own hover tooltips until a recipe is open.
            // The selected recipe pane has separate ingredient hover handling below.
            boolean hover=!recipeTab && inside(mx,my,x,y,CELL-1,CELL-1) && !sourceOpen && !sortOpen;
            if(item==selected || hover) g.fill(x,y,x+CELL-1,y+CELL-1,item==selected?0xff5a3457:0xff443447);
            g.item(item.stack,x+4,y+3);
            if(item.count>1) {
                String count=item.count>=1_000?String.format(Locale.US,"%.1fk",item.count/1_000.0):number(item.count);
                if(font.width(count)>CELL-3) count=String.format(Locale.US,"%.0fk",item.count/1_000.0);
                int countWidth=font.width(count);
                g.text(font,count,x+CELL-2-countWidth,y+CELL-10,0xffffffff,false);
            }
            if(hover) hovered=item;
        }
        if(filtered.isEmpty()) label(g,all.isEmpty()?"Open storage to sync items.":"No matching items.",gridX+4,gridY+8,gridW-8,0xffaab2c7);
        g.fill(detailX,gridY-2,left+panelW-10,top+panelH-23,0xff171923);
        if(selected==null) {
            transferAmount.setVisible(false);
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
            if(recipeSearch) {
                transferAmount.setVisible(false);
            } else {
            int tabY=gridY+59;
            g.fill(detailX+5,tabY,detailX+detailW-5,tabY+18,0xff252331);
            g.fill(detailX+6+(recipeTab?70:0),tabY+1,detailX+75+(recipeTab?70:0),tabY+17,0xff493047);
            label(g,"Locations",detailX+10,tabY+5,64,recipeTab?0xffaeb1c0:Ui.ACCENT);
            label(g,"Recipe",detailX+79,tabY+5,detailW-88,recipeTab?Ui.ACCENT:0xffaeb1c0);
            transferAmount.setVisible(!recipeTab&&hasSackSource(selected));
            if(!recipeTab) {
                boolean transfer=hasSackSource(selected);
                int transferY=gridY+gridH-39;
                int slots=Math.max(0,(gridH-(transfer?150:100))/LINE);
                for(int i=0;i<slots && i+locationScroll<selected.locations.size();i++) {
                    var e=selected.locations.get(i+locationScroll);
                    int y=gridY+81+i*LINE;
                    if(inside(mx,my,detailX+4,y,detailW-8,LINE)) g.fill(detailX+4,y,detailX+detailW-4,y+LINE,0xff3c3040);
                    label(g,e.location(),detailX+8,y+1,detailW-16,0xfff2f1f8);
                    label(g,number(e.count())+(e.command()!=null || e.source()==ItemSearchData.Source.CHESTS?"  ›":""),detailX+8,y+11,detailW-16,0xffb4bac8);
                }
                if(transfer) {
                    int amountX=detailX+8,amountY=transferY+17;
                    transferAmount.setX(amountX);transferAmount.setY(amountY);
                    transferAmount.setWidth(67);transferAmount.setHeight(18);
                    g.fill(detailX+5,transferY-2,detailX+detailW-5,transferY+39,0xff252331);
                    label(g,"Transfer to inventory?",detailX+9,transferY+2,detailW-18,Ui.ACCENT);
                    g.fill(amountX+72,amountY,detailX+detailW-8,amountY+18,0xff493047);
                    label(g,"Take",amountX+82,amountY+5,detailW-105,0xffffffff);
                }
            }
            }
        }
        if((recipeSearch||recipeTab)&&selected!=null) {
            g.fill(recipePaneX()-2,recipePaneY()-2,recipePaneX()+recipePaneW()+2,
                recipePaneY()+recipePaneH(),0xff171923);
            drawRecipe(g,mx,my);
        }
        String footer=filtered.size()+(recipeSearch?" recipes · ":" items · ")+(UnsClient.STATS.flag("itemSearchBazaar",false)?"Bazaar":"NPC sell")+" · Scroll to browse";
        label(g,footer,left+10,top+panelH-12,panelW-150,0xff929bb0);
        label(g,"UNS ME Terminal",left+panelW-135,top+panelH-12,125,Ui.ACCENT);
        super.extractRenderState(g,mx,my,delta);
        if(sourceOpen) {
            dropdown(g,sourceX(),top+77,sourceW(),sourceLabels(),category,mx,my);
        } else if(sortOpen) {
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
        hoveredRecipeStack=ItemStack.EMPTY;
        int px=recipePaneX(),py=recipePaneY(),pw=recipePaneW(),ph=recipePaneH();
        String id=recipeItemId();
        ItemStack output=recipeItemStack();
        List<RecipeBrowserData.Recipe> recipes=RecipeBrowserData.recipes(id);
        String title=output.isEmpty()?id.replace('_',' '):SackValues.clean(output.getHoverName().getString());
        int iconX=px+8,titleX=px+30;
        if(!recipePath.isEmpty()) {
            g.fill(px+6,py+4,px+78,py+23,0xff292431);
            label(g,"‹ Back",px+12,py+9,60,Ui.ACCENT);
            iconX=px+86;titleX=px+108;
        }
        if(!output.isEmpty()) g.item(output,iconX,py+5);
        if(recipeTab&&!recipeSearch) {
            g.fill(px+pw-76,py+4,px+pw-8,py+23,0xff292431);
            label(g,"‹ Locations",px+pw-71,py+9,58,Ui.ACCENT);
        }
        g.fill(px+pw-140,py+4,px+pw-82,py+23,0xff292431);
        label(g,"Track",px+pw-132,py+9,48,0xff80ff80);
        int titleRight=recipeTab&&!recipeSearch?px+pw-146:px+pw-146;
        label(g,title,titleX,py+9,Math.max(0,titleRight-titleX),0xff39e889);

        int typeY=py+28;
        if(recipes.size()>1) {
            int each=Math.max(1,(pw-16)/recipes.size());
            for(int i=0;i<recipes.size();i++) {
                int x=px+8+i*each;
                g.fill(x,typeY,x+each-3,typeY+18,i==recipeIndex?0xff493047:0xff252331);
                label(g,recipes.get(i).type(),x+5,typeY+5,each-11,i==recipeIndex?Ui.ACCENT:0xffb4bac8);
            }
        } else {
            g.fill(px+8,typeY,px+pw-8,typeY+18,0xff252331);
            label(g,recipes.isEmpty()?"NO RECIPE FOUND":recipes.get(0).type().toUpperCase(Locale.ROOT)+" RECIPE",
                px+14,typeY+5,pw-28,Ui.ACCENT);
        }

        int viewY=py+50;
        int half=Math.max(1,(pw-21)/2);
        g.fill(px+8,viewY,px+8+half,viewY+18,recipeView==RecipeView.TREE?0xff493047:0xff252331);
        g.fill(px+13+half,viewY,px+13+half*2,viewY+18,recipeView==RecipeView.CRAFTING?0xff493047:0xff252331);
        label(g,"Tree",px+15,viewY+5,half-12,recipeView==RecipeView.TREE?Ui.ACCENT:0xffb4bac8);
        label(g,"Crafting",px+20+half,viewY+5,half-12,recipeView==RecipeView.CRAFTING?Ui.ACCENT:0xffb4bac8);
        int contentY=py+76;
        if(recipes.isEmpty()) {
            label(g,"No crafting or Forge recipe is available for this item.",px+10,contentY,pw-20,0xffb4bac8);
            return;
        }
        if(recipeIndex>=recipes.size()) recipeIndex=0;
        RecipeBrowserData.Recipe recipe=recipes.get(recipeIndex);
        if(recipe.seconds()>0) {
            label(g,"Forge time: "+(recipe.seconds()/3600)+"h "+((recipe.seconds()%3600)/60)+"m",px+10,contentY,pw-20,0xffffd78c);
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
            g.fill(cx,cy,cx+cell,cy+cell,0xff252331);
            if(i<ingredients.size()) {
                var ingredient=ingredients.get(i);
                ItemStack source=ingredientStack(ingredient);
                if(!source.isEmpty()) {
                    ItemStack shown=source.copy();
                    shown.setCount(Math.max(1,ingredient.count()));
                    g.item(shown,cx+(cell-16)/2,cy+(cell-16)/2);
                    if(inside(mx,my,cx,cy,cell,cell)) hoveredRecipeStack=shown.copy();
                } else if(!ingredient.id().isBlank()) label(g,ingredient.id().replace('_',' '),cx+2,cy+cell/2-3,cell-5,0xffe8e6ef);
            }
        }
        int outputX=x+cell*3+gap*3+arrow,outputY=y+8+cell+gap;
        g.text(font,"➜",x+cell*3+gap*2,outputY+(cell-font.lineHeight)/2,Ui.ACCENT,false);
        if(!output.isEmpty()) {
            g.fill(outputX,outputY,outputX+cell,outputY+cell,0xff32263a);
            g.item(output,outputX+(cell-16)/2,outputY+(cell-16)/2);
            if(inside(mx,my,outputX,outputY,cell,cell)) hoveredRecipeStack=output.copy();
        }
        label(g,"Click an ingredient to inspect its recipe.",px+10,y+cell*3+gap*2+16,pw-20,0xffaab2c7);
    }

    private int craftingCell(int paneWidth) { return Math.clamp((paneWidth-23)/4,18,38); }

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
            label(g,number(recipeTargetCount)+"× "+SackValues.clean(output.getHoverName().getString()),px+30,rootY+4,pw-40,0xff39e889);
            if(inside(mx,my,px+7,rootY,pw-14,18)) hoveredRecipeStack=output.copy();
        }
        for(int i=0;i<Math.min(visible,tree.size()-locationScroll);i++) {
            TreeRow node=tree.get(i+locationScroll);
            int rowY=y+TREE_ROW_START+i*rowHeight,x=px+10+node.depth()*20;
            int endX=px+pw-8;
            g.fill(x,rowY+2,x+1,rowY+18,0xff6e7785);
            g.fill(x,rowY+17,Math.min(endX,x+13),rowY+18,0xff6e7785);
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
            label(g,text,textX,rowY+5,endX-textX-actionWidth,node.expandable()?0xff38dbe8:0xfff1f1f6);
            if(node.expandable()) label(g,node.expanded()?"[−]":"[+]",endX-actionWidth,rowY+5,actionWidth,Ui.ACCENT);
            if(!stack.isEmpty()&&inside(mx,my,x+12,rowY+1,18,18)) {
                hoveredRecipeStack=stack.copy();
                hoveredRecipeStack.setCount((int)Math.clamp(node.count(),1,Integer.MAX_VALUE));
            }
        }
        if(tree.size()>visible) label(g,"Scroll to view more ingredients",px+8,y+ph-13,pw-16,0xff969caf);
    }

    private void appendTree(List<TreeRow> rows,String parent,int depth,RecipeBrowserData.Recipe recipe,
                            Set<String> ancestors,long parentCount) {
        List<RecipeBrowserData.Ingredient> ingredients=aggregateIngredients(recipe.ingredients());
        for(int i=0;i<ingredients.size();i++) {
            RecipeBrowserData.Ingredient ingredient=ingredients.get(i);
            if("empty".equalsIgnoreCase(ingredient.type())) continue;
            String path=parent+"/"+i;
            long count=ingredient.count()>0&&parentCount>Long.MAX_VALUE/ingredient.count()
                ?Long.MAX_VALUE:parentCount*ingredient.count();
            List<RecipeBrowserData.Recipe> childRecipes=ingredient.id().isBlank()?List.of():RecipeBrowserData.recipes(ingredient.id());
            boolean expandable=!childRecipes.isEmpty()&&!ancestors.contains(ingredient.id());
            boolean expanded=expandedTreeRows.contains(path)&&expandable;
            rows.add(new TreeRow(path,ingredient,count,depth,expandable,expanded));
            if(expanded) {
                Set<String> next=new HashSet<>(ancestors);next.add(ingredient.id());
                appendTree(rows,path,depth+1,childRecipes.get(0),next,count);
            }
        }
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
        if(inside(x,y,left+10,top+57,62,20)) {setRecipeMode(false);return true;}
        if(inside(x,y,left+75,top+57,68,20)) {setRecipeMode(true);return true;}
        if(!recipeSearch&&inside(x,y,sourceX(),top+57,sourceW(),20)) {dropdownScroll=0;sourceOpen=true;return true;}
        if(inside(x,y,sortX(),top+57,sortW(),20)) {dropdownScroll=0;sortOpen=true;return true;}
        if(!(recipeSearch&&selected!=null)&&!recipeTab&&inside(x,y,gridX,gridY,columns*CELL,rows*CELL)) {
            int col=(int)(x-gridX)/CELL,row=(int)(y-gridY)/CELL;
            int index=(scroll+row)*columns+col;
            if(index<filtered.size()) {selected=filtered.get(index);locationScroll=0;recipeTab=recipeSearch;recipePath.clear();recipeIndex=0;}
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
            if(inside(x,y,px+pw-140,py+4,58,19)) {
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
                        long required=recipeTargetCount>Long.MAX_VALUE/Math.max(1,ingredient.count())
                            ?Long.MAX_VALUE:recipeTargetCount*Math.max(1,ingredient.count());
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
            int count=sourceOpen?sources.size()+1:Sort.values().length;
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
