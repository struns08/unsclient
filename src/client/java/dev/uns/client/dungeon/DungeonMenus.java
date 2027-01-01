package dev.uns.client.dungeon;

import static dev.uns.client.DungeonTools.*;
import static dev.uns.client.dungeon.DungeonManager.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.uns.client.mixin.ContainerSlotClickAccessor;
import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class DungeonMenus {
    private static final Pattern FLOOR=Pattern.compile("Floor (VII|VI|IV|V|III|II|I)\\b");
    private static final Pattern LEVEL=Pattern.compile("(Archer|Berserk|Healer|Mage|Tank) \\((\\d{1,2})\\)");
    private static final Pattern RARE=Pattern.compile("^(?:\\[[^]]+] )?\\w+ (?:unlocked|found) (?:a |an )?(Necron's Handle|Implosion|Wither Shield|Shadow Warp|Giant's Sword|Dark Claymore|Shadow Assassin Chestplate|Recombobulator 3000)(?: IV)?!?$");
    private record Row(String text,int color) {}
    private record Mark(String number,String detail,int color) {}
    private record Leap(int index,String name,boolean online) {}
    private static final Map<Integer,Mark> marks=new HashMap<>();
    private static final List<Row> rows=new ArrayList<>();
    private static final List<Leap> leaps=new ArrayList<>();
    private static AbstractContainerScreen<?> current;
    private static int refreshed=-1,revision=-1;
    private static final org.joml.Matrix3x2f screenToGui=new org.joml.Matrix3x2f();
    private static LeapMenuRules.MapBox leapMap;
    private static LeapMenuRules.Large largeLayout;
    private static boolean consumeRelease;
    private static long lastLeap;
    private static final Pattern PAGE=Pattern.compile("^\\((\\d{1,2})/\\d+\\)");
    private record History(int runs,int unopened,int rerolled) {}
    private static final Map<Integer,History> pages=new TreeMap<>();
    private static int page;
    static int used;
    private DungeonMenus() {}
    static void reset() {clear();pages.clear();page=used=0;}
    private static void clear() {current=null;rows.clear();marks.clear();leaps.clear();leapMap=null;largeLayout=null;refreshed=revision=-1;}
    public static boolean largeLeap(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> gui && gui.getMenu() instanceof ChestMenu
            && active() && clean(screen.getTitle().getString()).equals("Spirit Leap") && on("leapOverlay.enableLeapOverlay")
            && on("leapOverlay.showMap") && on("leapOverlay.largeMap");
    }
    private static List<LeapMenuRules.Target> targets() {
        return DungeonMap.leapTargets().stream().map(t->new LeapMenuRules.Target(t.name(),t.x(),t.y(),
            t.eligible()&&leaps.stream().anyMatch(l->l.online&&l.name.equals(t.name())))).toList();
    }
    private static String largeTarget(double x,double y) {
        if(leapMap==null||!leapMap.contains(x,y)||isInBoss()||!on("leapOverlay.clickMap"))return null;
        var list=targets();double mx=leapMap.localX(x),my=leapMap.localY(y);
        String name=LeapMenuRules.target(list,mx,my,Math.max(8,12*128/leapMap.size()));
        return name!=null?name:DungeonMap.leapRoomTarget(list,mx,my);
    }
    /** Called before vanilla processes outside-container clicks, which can drop a held stack. */
    public static boolean mouseButton(Screen screen,MouseButtonEvent event,int action) {
        if(largeLeap(screen)) {
            // Every click belongs to the replacement UI, including empty areas and right-clicks.
            if(action==InputConstants.RELEASE) {if(event.button()==InputConstants.MOUSE_BUTTON_LEFT)consumeRelease=false;return true;}
            if(action!=InputConstants.PRESS||event.button()!=InputConstants.MOUSE_BUTTON_LEFT)return true;
            consumeRelease=true;
            if(current!=screen||largeLayout==null)return true;
            if(largeLayout.close().contains(event.x(),event.y())) {screen.onClose();return true;}
            int count=Math.min(4,leaps.size());
            for(int i=0;i<count;i++) if(largeLayout.card(i,count).contains(event.x(),event.y())) {
                if(leaps.get(i).online)leapTo(current,leaps.get(i).name);return true;
            }
            String name=largeTarget(event.x(),event.y());if(name!=null)leapTo(current,name);
            return true;
        }
        if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT) return false;
        if(consumeRelease && action==InputConstants.RELEASE) {consumeRelease=false;return true;}
        if(action!=InputConstants.PRESS || screen!=current || leapMap==null || !active()
                || !on("leapOverlay.clickMap") || !on("leapOverlay.showMap") || !on("leapOverlay.enableLeapOverlay")) return false;
        var local=screenToGui.transformPosition((float)event.x(),(float)event.y(),new org.joml.Vector2f());
        if(!leapMap.contains(local.x,local.y)) return false;
        consumeRelease=true;
        var targets=targets();
        String name=LeapMenuRules.target(targets,leapMap.localX(local.x),leapMap.localY(local.y),Math.max(6,7*128/leapMap.size()));
        if(name!=null) leapTo(current,name);
        return true;
    }
    private static void leapTo(AbstractContainerScreen<?> gui,String name) {
        long now=System.nanoTime()/1_000_000;
        if(now-lastLeap<750 || Minecraft.getInstance().gui.screen()!=gui || !clean(gui.getTitle().getString()).equals("Spirit Leap")) return;
        for(var target:leaps) if(target.name.equals(name) && target.online) {
            var slot=gui.getMenu().getSlot(target.index);
            String lore=lore(slot.getItem()).toLowerCase(Locale.ROOT);
            if(!slot.getItem().is(Items.PLAYER_HEAD) || !name(slot).equals(name) || lore.contains("dead") || lore.contains("offline")
                || API.getTeammates().stream().anyMatch(p->p.getName().equals(name)&&p.getDead())) return;
            lastLeap=now;
            ((ContainerSlotClickAccessor)gui).uns$slotClicked(slot,slot.index,0,ContainerInput.PICKUP);
            leaps.clear();leapMap=null;return;
        }
    }
    static void install(Screen screen) {
        if(!(screen instanceof AbstractContainerScreen<?> gui) || !(gui.getMenu() instanceof ChestMenu)) return;
        ScreenEvents.remove(screen).register(s->{if(current==s) clear();});
        ScreenEvents.afterForeground(screen).register((s,g,x,y,delta)->{
            if(current!=s || !skyblock) return;
            if(largeLeap(s))return;
            // Fabric invokes this inside the container's translated foreground pose.
            // Leap panels and their mouse bounds both use absolute screen coordinates.
            if(!leaps.isEmpty()) {
                g.pose().pushMatrix();g.pose().identity();draw(gui,g);g.pose().popMatrix();
            } else draw(gui,g);
        });
        ScreenKeyboardEvents.allowKeyPress(screen).register((s,event)->{
            if(largeLeap(s) && (event.key()==InputConstants.KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(event))) {s.onClose();return false;}
            if(largeLeap(s)) {
                int n=event.key()-InputConstants.KEY_1;
                if(on("leapOverlay.leapKeybinds")&&current==s&&n>=0&&n<leaps.size()&&n<4&&leaps.get(n).online)leapTo(gui,leaps.get(n).name);
                return false; // Do not swap, drop or manipulate hidden inventory slots.
            }
            if(current!=s || leaps.isEmpty() || !active() || !on("leapOverlay.leapKeybinds")) return true;
            int n=event.key()-InputConstants.KEY_1;
            if(n<0 || n>=leaps.size() || n>3) return true;
            var target=leaps.get(n);
            if(target.online) leapTo(gui,target.name);
            return false;
        });
        ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,h,v)->!largeLeap(s));
    }
    static void chat(String s) {
        if(!active()) return;
        if(s.startsWith("You used a Kismet Feather") || s.startsWith("You rerolled a chest")) used=1;
        if(on("rareEffects")) {
            var m=RARE.matcher(s);
            if(m.matches()) alert(m.group(1));
        }
    }
    private static String name(Slot slot) {return clean(slot.getItem().getHoverName().getString());}
    static String lore(ItemStack item) {
        var data=item.get(DataComponents.LORE);
        if(data==null) return "";
        var text=new StringJoiner("\n");
        for(var line:data.lines()) text.add(clean(line.getString()));
        return text.toString();
    }
    public static boolean block(AbstractContainerScreen<?> gui,Slot slot) {
        if(!skyblock || slot==null || !(gui.getMenu() instanceof ChestMenu menu) || slot.index<0 || slot.index>=menu.getRowCount()*9) return false;
        String title=clean(gui.getTitle().getString());
        if(gui==current && (title.endsWith("Croesus") || title.endsWith("Vesuvius")) && slot.getItem().is(Items.ARROW)) {
            if(slot.index==53) page=Math.min(2,page+1);
            if(slot.index==45) page=Math.max(0,page-1);
        }
        if((title.equals("Catacombs Gate") || title.equals("Select Floor")) && name(slot).contains("Catacombs") && preventCreation()) return true;
        if(gui==current && on("leapOverlay.enableLeapMessage")) for(var l:leaps)
            if(slot.index==l.index && l.online && l.name.equals(name(slot))) party(text("leapMessage","Leaped to [name]!").replace("[name]",l.name));
        return false;
    }
    static boolean preventCreation() {
        if(!skyblock || !on("creationCooldown") || !on("blockCreation") || DungeonRun.creation<=DungeonRun.now()) return false;
        DungeonRun.local("Instance cooldown · "+(1+(DungeonRun.creation-DungeonRun.now())/1000)+"s");
        return true;
    }
    public static void update(AbstractContainerScreen<?> gui) {
        if(!skyblock || !(gui.getMenu() instanceof ChestMenu menu) || !group(72) && !group(73)) return;
        if(current==gui && revision==menu.getStateId() && ticks-refreshed<5) return;
        clear();
        current=gui;revision=menu.getStateId();refreshed=ticks;
        String title=clean(gui.getTitle().getString());
        int limit=menu.getRowCount()*9;
        boolean leap=active() && title.equals("Spirit Leap") && on("leapOverlay.enableLeapOverlay");
        boolean finder=(title.equals("Party Finder") || title.equals("Catacombs Gate")) && on("fancyPartyFinder");
        boolean croesus=title.matches("(?:\\(\\d+/\\d+\\) )?(Croesus|Vesuvius)") && group(73);
        boolean compare=title.matches("(?:Master )?Catacombs - Flo.*") && on("dungeonChestProfit.croesusProfit");
        boolean rewards=DungeonLoot.CHEST.matcher(title).matches() && group(73) && limit>=54;
        boolean salvage=title.startsWith("Salvage Items") && on("salvageHelper");
        boolean sell=(title.equals("Ophelia") || title.equals("Booster Cookie")) && on("sellableItemsHighlighter");
        if(!leap && !finder && !croesus && !compare && !rewards && !salvage && !sell) return;
        int unopened=0,count=0,rerolled=0,feathers=0;
        String bestName="";
        double best=Double.NEGATIVE_INFINITY;
        for(var slot:menu.slots) {
            if(!slot.hasItem()) continue;
            var item=slot.getItem();
            if(slot.index>=limit) {
                if(rewards && id(item).equals("KISMET_FEATHER")) feathers+=item.getCount();
                if(sell && slot.index<limit+27 && DungeonLoot.sellable(item,name(slot)) ||
                    salvage && DungeonLoot.salvage(item,lore(item))) mark(slot,"","",0xffffd04a);
                continue;
            }
            String name=name(slot);
            if(name.isBlank()) continue;
            String lore=lore(item);
            if(leap && item.is(Items.PLAYER_HEAD)) leap(slot,name,lore);
            if(finder) listing(slot,name,lore);
            if(croesus && (lore.contains("No chests opened yet!") || lore.contains("No more chests to open!") || lore.toLowerCase(Locale.ROOT).contains("opened chest:"))) {
                count++;
                boolean pending=lore.contains("No chests opened yet!");
                if(pending) unopened++;
                boolean spent=lore.contains("Kismet Feather");
                if(spent) rerolled++;
                if(on("croesusHelper")) mark(slot,spent && on("showUsedKismets")?"K":"","",
                    pending?0xff56dd87:lore.contains("No more chests to open!")?0xffec5959:0xff919191);
            }
            if(compare && DungeonLoot.CHEST.matcher(name).matches() && lore.contains("Contents")) {
                var quote=DungeonLoot.croesus(lore);
                rows.add(new Row(name+"   "+quote.summary(),quote.tint()));
                mark(slot,"",quote.summary(),quote.tint());
                if(!quote.missing && quote.rewards>0 && quote.profit()>best) {best=quote.profit();bestName=name;}
            }
        }
        if(croesus) {
            var match=PAGE.matcher(title);
            if(match.find()) page=Math.clamp(Integer.parseInt(match.group(1))-1,0,2);
            else if(limit<=45 || !menu.getSlot(45).getItem().is(Items.ARROW)) page=0;
            if(count>0 || limit>22 && name(menu.getSlot(22)).equals("No treasures!")) {
                pages.put(page,new History(count,unopened,rerolled));
                if(count<28) pages.keySet().removeIf(i->i>page);
            }
            int last=0;
            count=unopened=rerolled=0;
            for(var entry:pages.entrySet()) {
                var h=entry.getValue();
                count+=h.runs;unopened+=h.unopened;rerolled+=h.rerolled;
                last=Math.max(last,entry.getKey()*28+h.runs);
            }
            if(on("croesusUnopened")) rows.add(new Row("Unopened   "+unopened+" / "+count,0xff83e8c7));
            if(on("showUsedKismets")) rows.add(new Row("Rerolled   "+rerolled,0xffaadeff));
            if(on("croesusLimit") && last>=55) rows.add(new Row("Croesus history nearly full",0xffff8654));
        }
        if(compare && on("croesusHelper") && !bestName.isBlank()) rows.addFirst(new Row("Best   "+bestName,0xff8af5cc));
        if(rewards && !menu.getSlot(31).getItem().isEmpty()) {
            var quote=DungeonLoot.chest(menu);
            if(active() && quote.rerolled) used=1;
            if(on("dungeonChestProfit.enableProfitCalculator")) {
                rows.add(new Row("Loot   "+String.format(Locale.ROOT,"%,.0f",quote.value),0xffe8eaf0));
                rows.add(new Row("Cost   "+String.format(Locale.ROOT,"%,.0f",quote.cost),0xffffc060));
                rows.add(new Row("Profit   "+quote.summary(),quote.tint()));
                if(quote.missing || quote.rewards==0) rows.add(new Row("?  Incomplete prices",color("unknownColor",1)));
            }
            if(on("kismetStackSize") && name(menu.getSlot(50)).contains("Reroll")) {
                var sacks=tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI.INSTANCE.getSackItems();
                mark(menu.getSlot(50),Integer.toString(feathers+sacks.getOrDefault("KISMET_FEATHER",0)),"Inventory + sacks",0xff9ddafa);
            }
        }
    }
    private static void mark(Slot slot,String number,String detail,int color) {marks.put(slot.index,new Mark(number,detail,color));}
    private static void leap(Slot slot,String name,String lore) {
        var p=API.getTeammates().stream().filter(t->name.equals(t.getName())).findFirst().orElse(null);
        String state=lore.toLowerCase(Locale.ROOT);
        String status=state.contains("offline")?"offline":state.contains("dead") || p!=null && p.getDead()?"dead":"";
        boolean online=status.isEmpty();
        if(online) for(String line:board(Minecraft.getInstance())) if(line.startsWith("[") && line.contains(" "+name+" ")) status=line.substring(line.indexOf(name)+name.length()).strip();
        leaps.add(new Leap(slot.index,name,online));
        String key=on("leapOverlay.leapKeybinds")?Integer.toString(leaps.size()):"";
        int tint=online?DungeonMobs.classColor(name):0xff999999;
        mark(slot,key,status,tint);
        rows.add(new Row(key+"  "+name+"  "+(p==null||p.getDungeonClass()==null?"":p.getDungeonClass()+" ")+status,tint));
    }
    private static void listing(Slot slot,String name,String lore) {
        String all=name+"\n"+lore;
        var floor=FLOOR.matcher(all);
        String n=floor.find()?""+DungeonLoot.ROMAN.indexOf(floor.group(1)):"";
        var levels=LEVEL.matcher(lore);
        int min=100;
        var missing=new LinkedHashSet<>(List.of("Archer","Berserk","Healer","Mage","Tank"));
        while(levels.find()) {min=Math.min(min,Integer.parseInt(levels.group(2)));missing.remove(levels.group(1));}
        if(n.isBlank() && min==100) return;
        String query=text("partyFilter","").strip().toLowerCase(Locale.ROOT);
        String code=(all.contains("Master") || all.contains("MM ")?"M":"F")+n;
        boolean filter=!query.isBlank() && !(all+" "+code).toLowerCase(Locale.ROOT).contains(query) || min<number("partyLevelMin",0,51);
        boolean carry=on("partyCarry") && all.matches("(?is).*(?:carr?y|carr?ies|\\d+(?:\\.\\d+)? ?(?:mil|[km])\\b).*");
        boolean privateGroup=on("partyNonPug") && all.matches("(?is).*\\b(perm|guild|private|discord|vc)\\b.*");
        boolean denied=on("partyIneligible") && (all.contains("Requires ") || all.contains("don't meet") || all.contains("Complete previous floor"));
        String label=denied?"Ineligible":carry?"Carry":privateGroup?"Private":code;
        if(min<100 && on("partyLevel")) label+=" · Lv "+min;
        if(min<100 && on("partyMissing") && !missing.isEmpty()) label+="\nNeed  "+String.join(", ",missing);
        int c=filter?0xff343943:denied?0xfff26161:carry?0xffffb548:privateGroup?0xffca90fd:
            on("partyLevel") && min<100?DungeonParty.levelColor(min):0xff65dbaa;
        mark(slot,on("partyFloor")?n:"",label,c);
    }
    public static void drawSlot(GuiGraphicsExtractor g,AbstractContainerScreen<?> gui,Slot slot) {
        if(gui!=current || !skyblock) return;
        var m=marks.get(slot.index);
        if(m==null) return;
        g.fill(slot.x,slot.y,slot.x+16,slot.y+16,(m.color&0xffffff)|(m.color==0xff343943?0xbb000000:0x49000000));
        if(!m.number.isEmpty()) {
            var f=Minecraft.getInstance().font;
            g.text(f,m.number,slot.x+17-f.width(m.number),slot.y+9,0xffffffff,true);
        }
    }
    private static void draw(AbstractContainerScreen<?> gui,GuiGraphicsExtractor g) {
        var a=(ContainerSlotClickAccessor)gui;
        screenToGui.set(g.pose()).invert();
        leapMap=null;
        if(!leaps.isEmpty() && on("leapOverlay.healthPanel")) healthPanel(gui,g);
        if(!leaps.isEmpty() && on("leapOverlay.healthPanel")) {
            // The health strip replaces the old left-hand health/class list.
            if(on("leapOverlay.showMap")&&DungeonMap.available()) {
                leapMap=LeapMenuRules.map(g.guiWidth(),g.guiHeight(),a.uns$leftPos(),a.uns$topPos(),a.uns$imageWidth());
                if(leapMap!=null) {g.pose().pushMatrix();g.pose().translate(leapMap.x(),leapMap.y());g.pose().scale(leapMap.size()/128,leapMap.size()/128);DungeonMap.drawLeap(g);g.pose().popMatrix();}
            }
            return;
        }
        var print=new ArrayList<>(rows);
        if(a.uns$hoveredSlot()!=null) {
            var m=marks.get(a.uns$hoveredSlot().index);
            if(m!=null && !m.detail.isBlank()) for(String line:m.detail.split("\n")) print.add(new Row(line,m.color));
        }
        if(print.isEmpty()) return;
        var font=Minecraft.getInstance().font;
        int side=a.uns$leftPos()-6;
        int width=12+print.stream().mapToInt(r->font.width(r.text)).max().orElse(0);
        int height=6+print.size()*11;
        float scale=Math.clamp((side-2f)/width,.5f,1f);
        var pose=g.pose();pose.pushMatrix();
        if(side<width*.5f+2) {scale=Math.min(1,(g.guiWidth()-4f)/width);pose.translate(2,2);}
        else pose.translate(side-width*scale,a.uns$topPos());
        pose.scale(scale,scale);g.fill(0,0,width,height,0xe2181c28);
        int y=4;
        for(var r:print) {g.text(font,r.text,5,y,r.color|0xff000000,true);y+=11;}
        pose.popMatrix();
        if(!leaps.isEmpty() && on("leapOverlay.showMap") && DungeonMap.available()) {
            leapMap=LeapMenuRules.map(g.guiWidth(),g.guiHeight(),a.uns$leftPos(),a.uns$topPos(),a.uns$imageWidth());
            if(leapMap!=null) {
                pose.pushMatrix();pose.translate(leapMap.x(),leapMap.y());
                pose.scale(leapMap.size()/128,leapMap.size()/128);DungeonMap.drawLeap(g);pose.popMatrix();
            }
        }
    }
    private static void healthPanel(AbstractContainerScreen<?> gui,GuiGraphicsExtractor g) {
        var a=(ContainerSlotClickAccessor)gui;
        int count=Math.min(4,leaps.size());if(count==0 || a.uns$topPos()<18) return;
        int card=94,w=card*count+8,h=34;
        float scale=Math.min(1,Math.min((g.guiWidth()-8f)/w,(a.uns$topPos()-6f)/h));
        float x=Math.clamp(a.uns$leftPos()+a.uns$imageWidth()/2f-w*scale/2,4,g.guiWidth()-w*scale-4);
        healthPanelAt(g,x,a.uns$topPos()-h*scale-4,scale,count,null,false);
    }
    private static void healthPanelAt(GuiGraphicsExtractor g,float x,float y,float scale,int count,String hovered,boolean buttons) {
        var mc=Minecraft.getInstance();var health=LeapMenuRules.health(board(mc));int card=94,w=card*count+8,h=34;
        var pose=g.pose();pose.pushMatrix();pose.translate(x,y);pose.scale(scale,scale);
        leapPanel(g,0,0,w,h);
        for(int i=0;i<count;i++) {
            var l=leaps.get(i);int dx=6+i*card;
            if(buttons&&l.name.equals(hovered))g.fill(dx-2,2,dx+card-2,h-2,l.online?0x6655bb88:0x44555555);
            var mate=API.getTeammates().stream().filter(p->p.getName().equals(l.name)).findFirst().orElse(null);
            var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(l.name);
            if(info!=null) PlayerFaceExtractor.extractRenderState(g,info.getSkin(),dx,9,16);
            String name=l.name;while(mc.font.width(leapText(name))>68 && name.length()>1) name=name.substring(0,name.length()-1);
            boolean dead=mate!=null&&mate.getDead();
            g.text(mc.font,leapText(name),dx+20,6,l.online&&!dead?DungeonMobs.classColor(l.name):0xff999999,false);
            String value=dead?"Dead":!l.online?"Offline / dead":buttons&&!on("leapOverlay.healthPanel")?"Click to leap":health.containsKey(l.name)?health.get(l.name)+" HP":"HP unavailable";
            g.text(mc.font,leapText(value),dx+20,20,!l.online||dead?0xffee7777:health.containsKey(l.name)?0xff55dd88:0xffaaaaaa,false);
        }
        pose.popMatrix();
    }
    /** Keep the server container alive, replacing its painting rather than opening another screen. */
    public static boolean replaceLeapRender(AbstractContainerScreen<?> gui,GuiGraphicsExtractor g,int mx,int my) {
        if(!largeLeap(gui))return false;
        update(gui);
        largeLayout=LeapMenuRules.large(g.guiWidth(),g.guiHeight(),Math.min(4,leaps.size()));leapMap=largeLayout.map();
        var mc=Minecraft.getInstance();var pose=g.pose();pose.pushMatrix();pose.identity();screenToGui.identity();
        g.fill(0,0,g.guiWidth(),g.guiHeight(),0xc010141c);
        g.centeredText(mc.font,leapText("SPIRIT LEAP"),g.guiWidth()/2,12,0xffeeeeff);
        var close=largeLayout.close();leapPanel(g,(int)close.x(),(int)close.y(),(int)close.width(),(int)close.height());
        g.text(mc.font,"×",(int)close.x()+7,(int)close.y()+5,close.contains(mx,my)?0xffff8888:0xffeeeeee,false);
        String hovered=largeTarget(mx,my);int count=Math.min(4,leaps.size());
        for(int i=0;i<count;i++)if(largeLayout.card(i,count).contains(mx,my))hovered=leaps.get(i).name;
        if(count>0) {
            var row=largeLayout.health();healthPanelAt(g,row.x(),row.y(),row.width()/(94*count+8),count,hovered,true);
        } else g.centeredText(mc.font,leapText("Loading teammates…"),g.guiWidth()/2,43,0xffbbbbbb);
        leapPanel(g,(int)leapMap.x()-3,(int)leapMap.y()-3,(int)leapMap.size()+6,(int)leapMap.size()+6);
        if(DungeonMap.available()&&!isInBoss()) {
            pose.pushMatrix();pose.translate(leapMap.x(),leapMap.y());pose.scale(leapMap.size()/128,leapMap.size()/128);
            DungeonMap.drawLargeLeap(g);
            if(hovered!=null)for(var target:targets())if(target.name().equals(hovered)) {
                int x=target.x()-8,y=target.y()-8;
                g.fill(x,y,x+16,y+1,0xff55ff88);g.fill(x,y+15,x+16,y+16,0xff55ff88);
                g.fill(x,y,x+1,y+16,0xff55ff88);g.fill(x+15,y,x+16,y+16,0xff55ff88);
            }
            pose.popMatrix();
        } else {
            g.fill((int)leapMap.x(),(int)leapMap.y(),(int)(leapMap.x()+leapMap.size()),(int)(leapMap.y()+leapMap.size()),0xe0182028);
            g.centeredText(mc.font,leapText(isInBoss()?"Boss room — choose a teammate above":"Waiting for dungeon map…"),g.guiWidth()/2,(int)(leapMap.y()+leapMap.size()/2),0xffcccccc);
        }
        String hint=hovered!=null?"Leap to "+hovered:on("leapOverlay.clickMap")?"Click a teammate, their head or their room":"Click a teammate above";
        g.centeredText(mc.font,leapText(hint),g.guiWidth()/2,(int)(leapMap.y()+leapMap.size()+10),0xffdddddd);
        pose.popMatrix();return true;
    }
}
