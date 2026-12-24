package dev.uns.client;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import kotlin.Unit;
import tech.thatgravyboat.skyblockapi.api.data.SkyBlockRarity;
import tech.thatgravyboat.skyblockapi.api.profile.PetsAPI;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockPetsRepo;
import tech.thatgravyboat.skyblockapi.api.events.info.TabWidget;
import tech.thatgravyboat.skyblockapi.api.events.info.TabWidgetChangeEvent;

/** Displays the equipped pet and its current XP progress, sourced from the tab-list pet widget. */
final class PetDisplay {
    private static final int WIDTH=238,HEIGHT=70;
    // Cumulative XP needed to reach level 100 for each rarity. Mythic and the
    // special rarities share the level 100 table with Legendary pets.
    private static final double COMMON_LEVEL_100_XP=5_624_785;
    private static final double UNCOMMON_LEVEL_100_XP=8_644_220;
    private static final double RARE_LEVEL_100_XP=12_626_665;
    private static final double EPIC_LEVEL_100_XP=17_222_200;
    private static final double LEGENDARY_LEVEL_100_XP=25_353_230;
    private static final DashboardTexture TEXTURE=new DashboardTexture("pet_display");
    private static final DashboardTexture RING=new DashboardTexture("pet_display_ring");
    private static final SmoothCanvas CANVAS=new SmoothCanvas();
    private static final SmoothCanvas RING_CANVAS=new SmoothCanvas();
    private static final Pattern PET_LINE=Pattern.compile("\\[Lvl\\s*(\\d+)](?:\\s*\\[\\d+])?\\s+([\\w ]+)",Pattern.CASE_INSENSITIVE);
    private static final Pattern PET_XP=Pattern.compile("([\\d,.]+)\\s*/\\s*([\\d,.]+[kmb]?)\\s*XP(?:\\s*\\([\\d.]+%\\))?",Pattern.CASE_INSENSITIVE);
    private static final Pattern PET_OVERFLOW_XP=Pattern.compile("\\+\\s*([\\d,.]+[kmb]?)\\s*XP",Pattern.CASE_INSENSITIVE);
    private static final Pattern PET_MENU_XP=Pattern.compile("^\\s*(?:▸\\s*)?([\\d,.]+[kmb]?)\\s+XP\\s*$",Pattern.CASE_INSENSITIVE);
    private static final Pattern PET_MENU_NAME=Pattern.compile("(?i)^\\[Lvl\\s*(\\d+)]\\s+(?:\\[\\d+[^]]*]\\s*)?(.+?)\\s*$");
    private static int textureColor,ringColor=-1,ringPercent=-1;
    private static String widgetPet="";
    private static int widgetLevel;
    private static double widgetXp,widgetNext;
    private static double widgetOverflowXp;
    private static String menuPet="",menuRarity="";
    private static int menuLevel;
    private static double menuTotalXp;
    private static boolean menuHasTotalXp;
    private static boolean widgetMaxed,widgetHasXp,widgetHasOverflowXp;
    private PetDisplay() {}

    static void tick(Minecraft client) {
        if(client.player==null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        String title=screen.getTitle().getString().replaceAll("§.","").strip();
        if(!title.matches("(?i)(?:\\(\\d+/\\d+\\) )?Pets(?::.*)?(?: \\(\\d+/\\d+\\))? ?")) return;
        String equipped=PetsAPI.INSTANCE.getPet();
        String rarity=PetsAPI.INSTANCE.getRarity()==null?"":PetsAPI.INSTANCE.getRarity().name();
        int level=PetsAPI.INSTANCE.getLevel();
        if(equipped==null || equipped.isBlank() || level<=0) return;
        double bestTotal=-1;boolean bestIsEquipped=false;
        for(var slot:screen.getMenu().slots) {
            ItemStack stack=slot.getItem();
            if(stack.isEmpty()) continue;
            Matcher name=PET_MENU_NAME.matcher(stack.getHoverName().getString().replaceAll("§.","").strip());
            if(!name.matches() || Integer.parseInt(name.group(1))!=level
                    || !name.group(2).toLowerCase(Locale.ROOT).contains(equipped.toLowerCase(Locale.ROOT))) continue;
            var lore=stack.get(DataComponents.LORE);
            if(lore==null) continue;
            boolean maxLevel=false;
            Double exact=null;
            for(var line:lore.lines()) {
                String text=line.getString().replaceAll("§.","").strip();
                if(text.equalsIgnoreCase("MAX LEVEL")) maxLevel=true;
                Matcher xpMatch=PET_MENU_XP.matcher(text);
                if(xpMatch.matches()) exact=parseXp(xpMatch.group(1));
            }
            if(maxLevel && exact!=null) {
                boolean isEquipped=lore.lines().stream().anyMatch(line->line.getString().replaceAll("§.","")
                    .toLowerCase(Locale.ROOT).contains("click to despawn"));
                if(exact>bestTotal || isEquipped&&!bestIsEquipped) {
                    bestTotal=exact;bestIsEquipped=isEquipped;
                }
            }
        }
        if(bestTotal>=0) {
            menuPet=equipped;menuRarity=rarity;menuLevel=level;
            menuTotalXp=bestTotal;menuHasTotalXp=true;
        }
    }

    static HudLayout.Bounds bounds(int width,int height) { return HudLayout.bounds(12,width,height,WIDTH,HEIGHT); }

    /** Copy the exact values from the incoming pet widget packet for same-frame HUD updates. */
    static void widgetUpdate(TabWidgetChangeEvent event) {
        if(event.getWidget()!=TabWidget.PET) return;
        String pet="";int level=0;double xp=0,next=0,overflowXp=0;
        boolean petFound=false,xpFound=false,maxedFound=false,maxed=false,overflowFound=false;
        for(var component:event.getNewComponents()) {
            String line=component.getString().replaceAll("§.","").strip();
            Matcher petMatch=PET_LINE.matcher(line);
            if(petMatch.find()) {level=Integer.parseInt(petMatch.group(1));pet=petMatch.group(2).strip();petFound=true;}
            Matcher xpMatch=PET_XP.matcher(line);
            if(xpMatch.find()) {
                xp=parseXp(xpMatch.group(1));next=parseXp(xpMatch.group(2));xpFound=true;
            }
            Matcher overflowMatch=PET_OVERFLOW_XP.matcher(line);
            if(overflowMatch.find()) {overflowXp=parseXp(overflowMatch.group(1));overflowFound=true;}
            if(line.toUpperCase(Locale.ROOT).contains("MAX LEVEL")) {maxed=true;maxedFound=true;}
        }
        if(petFound) {
            if(!widgetPet.equalsIgnoreCase(pet)) {
                widgetXp=widgetNext=widgetOverflowXp=0;
                widgetMaxed=widgetHasXp=widgetHasOverflowXp=false;
            }
            widgetPet=pet;widgetLevel=level;
        }
        if(xpFound) {widgetXp=xp;widgetNext=next;widgetMaxed=false;widgetHasXp=true;}
        if(maxedFound) {widgetMaxed=maxed;widgetHasXp=true;}
        if(overflowFound) {widgetOverflowXp=overflowXp;widgetHasOverflowXp=true;}
        if(!petFound&&!xpFound&&!maxedFound&&!overflowFound && event.getNewComponents().isEmpty()) {
            widgetPet="";widgetLevel=0;widgetXp=widgetNext=widgetOverflowXp=0;
            widgetMaxed=widgetHasXp=widgetHasOverflowXp=false;
        }
    }

    static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        Minecraft client=Minecraft.getInstance();
        if(!UnsClient.STATS.flag("petDisplay",false) || client.player==null || client.gui.screen()!=null
                || !SkyblockContext.onSkyblock(client)) return;
        String pet=PetsAPI.INSTANCE.getPet();
        if(pet==null || pet.isBlank()) return;
        int level=PetsAPI.INSTANCE.getLevel();
        double xp=PetsAPI.INSTANCE.getXp(),next=PetsAPI.INSTANCE.getXpToNextLevel();
        double apiPetXp=xp;
        boolean maxed=PetsAPI.INSTANCE.isMaxLevel();
        double overflowXp=0;boolean hasOverflowXp=false;
        if(widgetHasXp && widgetPet.equalsIgnoreCase(pet)) {
            level=widgetLevel;xp=widgetXp;next=widgetNext;maxed=widgetMaxed;
            overflowXp=widgetOverflowXp;hasOverflowXp=widgetHasOverflowXp;
        }
        String rarity=PetsAPI.INSTANCE.getRarity()==null?"":PetsAPI.INSTANCE.getRarity().name();
        int rarityColor=PetsAPI.INSTANCE.getRarity()==null?0xffe1e5f0:0xff000000|PetsAPI.INSTANCE.getRarity().getColor()&0xffffff;
        ItemStack icon=petIcon(pet,rarity,level);
        draw(g,bounds(g.guiWidth(),g.guiHeight()),pet,rarity,level,xp,next,maxed,overflowXp,hasOverflowXp,apiPetXp,icon,rarityColor);
    }

    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds b) {
        draw(g,b,"Mithril Golem","LEGENDARY",82,32500,48000,false,0,false,0,
            petIcon("Mithril Golem","LEGENDARY",82),0xffffc857);
    }

    private static void draw(GuiGraphicsExtractor g,HudLayout.Bounds b,String pet,String rarity,int level,
                             double xp,double next,boolean maxed,double overflowXp,boolean hasOverflowXp,double apiPetXp,
                             ItemStack icon,int rarityColor) {
        HudStyle.use(42);
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int accent=Ui.ACCENT;
        boolean background=UnsClient.STATS.flag("petDisplayBackground",true);
        boolean xpRing=UnsClient.STATS.flag("petDisplayRing",true);
        if(background && HudStyle.token(accent)!=textureColor) {
            TEXTURE.resize(WIDTH*2,HEIGHT*2);
            CANVAS.begin(TEXTURE.pixels(),WIDTH*2,HEIGHT*2,2);
            HudStyle.frame(CANVAS,WIDTH,HEIGHT,accent);
            CANVAS.end();TEXTURE.upload();textureColor=HudStyle.token(accent);
        }
        if(background) TEXTURE.draw(g,b.x(),b.y(),b.width(),b.height());
        var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());
        pose.scale(b.width()/(float)WIDTH,b.height()/(float)HEIGHT);
        var font=Minecraft.getInstance().font;
        int left=10;
        if(!icon.isEmpty()) {
            if(xpRing) drawRing(g,accent,maxed?1:next>0?Math.clamp(xp/next,0,1):0);
            // Pet art has a little transparent padding below its visual center; lift it
            // two pixels so the rendered animal sits centered inside the progress ring.
            if(!PetWikiIcon.draw(g,pet,4,9,48)) {
                pose.pushMatrix();
                pose.translate(28,33);pose.scale(2.8f,2.8f);
                PetIconRenderer.render(g,icon,-8,-8);
                pose.popMatrix();
            }
            left=64;
        }
        var name=Component.empty();
        if(level>0) name.append(HudFont.text("[Lvl "+level+"] ").copy().withStyle(style->style.withColor(ChatFormatting.GRAY)));
        name.append(HudFont.text(pet).copy().withStyle(style->style.withColor(rarityColor)));
        if(!rarity.isBlank()) name.append(HudFont.text("  "+titleCase(rarity)).copy().withStyle(style->style.withColor(rarityColor)));
        HudFont.draw(g,font,name,left,8,Ui.TEXT,false);
        String progress=maxed?"MAX LEVEL":format(xp)+" / "+format(next)+" XP";
        HudFont.draw(g,font,HudFont.text(progress),left,29,maxed?Ui.OK:Ui.MUTED,false);
        double remaining=Math.max(0,next-xp);
        double menuTotal=menuHasTotalXp && menuPet.equalsIgnoreCase(pet)
            && menuRarity.equalsIgnoreCase(rarity) && menuLevel==level?menuTotalXp:-1;
        double totalXp=maxed?totalPetXp(rarity,level,overflowXp,hasOverflowXp,apiPetXp,menuTotal):0;
        String detail=maxed?(totalXp>=0?format(totalXp)+" total XP":"Total XP unavailable")
            :format(remaining)+" XP to next level";
        HudFont.draw(g,font,HudFont.text(detail),left,42,maxed?(totalXp>=0?Ui.OK:Ui.MUTED):rarityColor,false);
        int barW=WIDTH-left-10,barY=58;
        if(UnsClient.STATS.flag("petDisplayBar",true)) {
            if(background) g.fill(left,barY,left+barW,barY+5,0xff292b35);
            double fraction=maxed?1:next>0?Math.clamp(xp/next,0,1):0;
            if(fraction>0) g.fill(left,barY,left+Math.max(1,(int)Math.round(barW*fraction)),barY+5,accent);
        }
        pose.popMatrix();
    }

    /** Returns cumulative XP only for standard level-100 pets; -1 means the
     *  pet has custom leveling data whose level-100 threshold is not known here. */
    private static double totalPetXp(String rarity,int level,double overflowXp,boolean hasOverflowXp,
                                     double apiPetXp,double exactMenuTotal) {
        if(exactMenuTotal>=0) return exactMenuTotal;
        if(level!=100) return -1;
        double level100=switch(rarity.toUpperCase(Locale.ROOT)) {
            case "COMMON" -> COMMON_LEVEL_100_XP;
            case "UNCOMMON" -> UNCOMMON_LEVEL_100_XP;
            case "RARE" -> RARE_LEVEL_100_XP;
            case "EPIC" -> EPIC_LEVEL_100_XP;
            case "LEGENDARY","MYTHIC","DIVINE","SPECIAL","VERY_SPECIAL" -> LEGENDARY_LEVEL_100_XP;
            default -> -1;
        };
        if(level100<0) return -1;
        double overflow=hasOverflowXp?overflowXp:apiPetXp;
        return level100+Math.max(0,overflow);
    }

    private static void drawRing(GuiGraphicsExtractor g,int accent,double fraction) {
        int percent=(int)Math.round(Math.clamp(fraction,0,1)*100);
        if(ringColor!=accent || ringPercent!=percent) {
            RING.resize(192,192);
            RING_CANVAS.begin(RING.pixels(),192,192,4);
            RING_CANVAS.arc(24,24,23,19,0,359.99f,0xff474a57);
            if(percent>0) RING_CANVAS.arc(24,24,23,19,0,percent*3.6f,accent);
            RING_CANVAS.end();RING.upload();ringColor=accent;ringPercent=percent;
        }
        // Linear downsampling keeps the oversampled circular edge smooth at HUD scale.
        RING.draw(g,0,7,56,56,com.mojang.renderpearl.api.textures.FilterMode.LINEAR);
    }

    private static ItemStack petIcon(String pet,String rarity,int level) {
        if(pet==null || pet.isBlank()) return ItemStack.EMPTY;
        String id=pet.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+","_").replaceAll("^_|_$","");
        try {
            SkyBlockRarity tier=rarity==null||rarity.isBlank()?SkyBlockRarity.COMMON:SkyBlockRarity.valueOf(rarity.toUpperCase(Locale.ROOT));
            ItemStack stack=SkyBlockPetsRepo.INSTANCE.getItemStackOrDefault(query->{
                query.setId(id);query.setRarity(tier);query.setLevel(Math.max(1,level));
                query.setSkin("");query.setHeldItem("");query.setShowStatBounds(false);
                return Unit.INSTANCE;
            });
            if(!stack.isEmpty() && !"barrier".equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())) return stack;
        } catch(RuntimeException | LinkageError ignored) { }
        Identifier spawnEgg=Identifier.fromNamespaceAndPath("minecraft",id.toLowerCase(Locale.ROOT)+"_spawn_egg");
        var item=BuiltInRegistries.ITEM.getValue(spawnEgg);
        if(item!=Items.AIR) return new ItemStack(item);
        return new ItemStack(Items.BONE);
    }

    private static double parseXp(String value) {
        String clean=value.replace(",","").strip().toLowerCase(Locale.ROOT);
        double factor=clean.endsWith("k")?1_000:clean.endsWith("m")?1_000_000:clean.endsWith("b")?1_000_000_000:1;
        if(factor!=1) clean=clean.substring(0,clean.length()-1);
        try {return Double.parseDouble(clean)*factor;} catch(NumberFormatException ignored) {return 0;}
    }

    private static String format(double value) {
        if(!Double.isFinite(value) || value<0) return "0";
        return NumberFormat.getIntegerInstance(Locale.US).format(Math.round(value));
    }
    private static String titleCase(String value) {
        String lower=value.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0))+lower.substring(1);
    }
}
