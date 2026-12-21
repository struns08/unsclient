package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;

/**
 * Local Slayer assistance. Detection and names are adapted from Skyblocker's
 * SlayerManager and slayers package. See THIRD_PARTY_NOTICES.md.
 */
public final class Slayers {
    private record Type(String boss, String[] minis, int[] health) {}
    private static final List<Type> TYPES=List.of(
        new Type("Revenant Horror",new String[]{"Revenant Sycophant","Revenant Champion","Deformed Revenant","Atoned Champion","Atoned Revenant"},new int[]{500,20000,400000,1500000,10000000}),
        new Type("Tarantula Broodfather",new String[]{"Tarantula Vermin","Tarantula Beast","Mutant Tarantula","Primordial Jockey","Primordial Viscount"},new int[]{750,30000,900000,2400000,10000000}),
        new Type("Sven Packmaster",new String[]{"Pack Enforcer","Sven Follower","Sven Alpha","Follower Soul","Primal Soul"},new int[]{2000,40000,750000,2000000}),
        new Type("Voidgloom Seraph",new String[]{"Voidling Devotee","Voidling Radical","Voidcrazed Maniac"},new int[]{300000,12000000,50000000,210000000}),
        new Type("Inferno Demonlord",new String[]{"Flare Demon","Kindleheart Demon","Burningsoul Demon"},new int[]{2500000,10000000,45000000,150000000}),
        new Type("Riftstalker Bloodfiend",new String[]{},new int[]{625,1100,1800,2400,3000})
    );
    private static final Pattern HEALTH=Pattern.compile("([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\s*[❤♥\\uE010]");
    private static final Pattern XP=Pattern.compile("(Zombie|Spider|Wolf|Enderman|Blaze|Vampire) Slayer LVL ([0-9]) - (?:Next LVL in ([\\d,]+) XP!|LVL MAXED OUT!)");
    private static final String[] FRIENDLY={"Zombie","Spider","Wolf","Enderman","Blaze","Vampire"};
    private static final int[][] MILESTONES={
        {5,15,200,1000,5000,20000,100000,400000,1000000},
        {5,25,200,1000,5000,20000,100000,400000,1000000},
        {10,30,250,1500,5000,20000,100000,400000,1000000},
        {10,30,250,1500,5000,20000,100000,400000,1000000},
        {10,30,250,1500,5000,20000,100000,400000,1000000},
        {20,75,240,840,2400}
    };
    private static final int[] TIER_XP={5,25,100,500,1500};
    private static final String[] TIERS={"I","II","III","IV","V"};
    private static final Map<Entity,Integer> outlines=new IdentityHashMap<>();
    private static Type quest;
    private static int tier=-1,ticks;
    private static boolean spawned;
    private static long spawnTime,noticeUntil,iceSince;
    private static String notice="",lastIndicator="";
    private static final Set<UUID> seenMinis=new HashSet<>();
    private static final Map<BlockPos,Long> beacons=new HashMap<>();
    private static long laserUntil;
    private static boolean hadBeacon,healNow;
    private static final List<BlockPos> EFFIGIES=List.of(new BlockPos(150,79,95),new BlockPos(193,93,119),
        new BlockPos(235,110,147),new BlockPos(293,96,134),new BlockPos(262,99,94),new BlockPos(240,129,118));
    private static final Set<BlockPos> unbrokenEffigies=new HashSet<>();
    private static ArmorStand bossStand;
    private static Entity bossMob;
    private static double current,maxHealth;
    private Slayers() {}
    private static boolean flag(String key,boolean fallback) {return UnsClient.STATS.flag("slayer."+key,fallback);}
    private static int highlightColor() {
        return VisualFeatures.PALETTE[UnsClient.STATS.option("slayerColor",1,VisualFeatures.PALETTE.length)];
    }
    private static void reset() {
        quest=null;tier=-1;spawned=false;spawnTime=0;bossStand=null;bossMob=null;
        current=maxHealth=0;outlines.clear();seenMinis.clear();beacons.clear();laserUntil=0;hadBeacon=false;lastIndicator="";iceSince=0;notice="";
    }
    public static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("slayer",false) || client.player==null || !SkyblockContext.onSkyblock(client)) {
            reset();unbrokenEffigies.clear();healNow=false;return;
        }
        updateRift(client);
        Type next=null;int nextTier=-1;boolean nextSpawn=false;
        for(String line:SkyblockContext.scoreboardLines(client)) {
            if(line.equals("Slay the boss!")) nextSpawn=true;
            for(Type type:TYPES) {
                String name=line.contains(type.boss)?type.boss:
                    type==TYPES.get(0)&&line.contains("Atoned Horror")?"Atoned Horror":
                    type==TYPES.get(1)&&line.contains("Conjoined Brood")?"Conjoined Brood":
                    type==TYPES.get(5)&&line.contains("Bloodfiend")?"Bloodfiend":"";
                if(name.isEmpty()) continue;
                var m=Pattern.compile(Pattern.quote(name)+"\\s+(III|IV|II|I|V)\\b").matcher(line);
                if(m.find()) for(int i=0;i<TIERS.length;i++) if(TIERS[i].equals(m.group(1))) {next=type;nextTier=i;}
            }
        }
        if(next!=quest || nextTier!=tier) {reset();quest=next;tier=nextTier;}
        if(quest==null) return;
        if(nextSpawn && !spawned) {spawnTime=System.currentTimeMillis();if(flag("bossAlert",true)) announce("SLAYER BOSS SPAWNED",0xffff5555);}
        if(!nextSpawn && spawned) {bossStand=null;bossMob=null;current=maxHealth=0;lastIndicator="";beacons.clear();laserUntil=0;}
        spawned=nextSpawn;
        if(++ticks%3!=0) return;
        outlines.clear();
        ArmorStand found=null;
        Set<UUID> nearbyMinis=new HashSet<>();
        var stands=client.level.getEntitiesOfClass(ArmorStand.class,client.player.getBoundingBox().inflate(32,16,32),Entity::hasCustomName);
        for(var stand:stands) {
            String name=stand.getName().getString();
            if(spawned && quest==TYPES.get(4) && flag("firePillar",true) && name.matches("[1-5]s [0-9]+ hits")
                && stand.distanceToSqr(client.player)<22*22 && !name.equals(lastIndicator)) {
                lastIndicator=name;announce(name,0xffad55ff);
            }
            if(spawned && quest==TYPES.get(3) && flag("nukekubi",true) && isNukekubi(stand))
                outlines.put(stand,0xff00ff00);
            if(spawned && (name.contains(quest.boss) || quest==TYPES.get(0)&&name.contains("Atoned Horror")
                    || quest==TYPES.get(1)&&name.contains("Conjoined Brood") || quest==TYPES.get(5)&&name.contains("Bloodfiend"))) {
                boolean owned=client.level.getEntitiesOfClass(ArmorStand.class,stand.getBoundingBox().inflate(1.5,2,1.5),
                    s->s.getName().getString().contains(client.getUser().getName())).size()>0;
                if(owned) found=stand;
            }
            if(Arrays.stream(quest.minis).anyMatch(name::contains)) {
                Entity mob=nearest(client,stand);
                if(mob!=null && flag("miniGlow",true)) outlines.put(mob,highlightColor());
                nearbyMinis.add(stand.getUUID());
                if(flag("miniAlert",true) && stand.distanceToSqr(client.player)<15*15 && !seenMinis.contains(stand.getUUID()))
                    announce(flag("miniName",false)?name:"SLAYER MINI-BOSS",0xffff5555);
            }
        }
        seenMinis.clear();seenMinis.addAll(nearbyMinis);
        bossStand=found;bossMob=found==null?null:nearest(client,found);
        if(bossMob!=null && flag("bossGlow",true)) outlines.put(bossMob,highlightColor());
        current=maxHealth=0;
        if(found!=null) {
            var m=HEALTH.matcher(found.getName().getString());
            if(m.find()) {current=number(m.group(1));maxHealth=number(m.group(2));}
            if(maxHealth<=0 && tier>=0 && tier<quest.health.length) maxHealth=quest.health[tier];
            if(quest==TYPES.get(4) && flag("attunement",true) && bossMob!=null) {
                int color=attunement(found,stands);
                if(color!=0) outlines.put(bossMob,color);
            }
            if(quest==TYPES.get(5)) vampireIndicators(client,found,stands);
            if(quest==TYPES.get(3)) {
                if(bossMob instanceof Enderman enderman) {
                    boolean holding=enderman.getCarriedBlock()!=null && enderman.getCarriedBlock().is(Blocks.BEACON);
                    if(holding && !hadBeacon && flag("yang",true)) announce("YANG GLYPH!",0xffff5555);
                    hadBeacon=holding;
                }
                if(bossMob!=null && bossMob.getVehicle()!=null && laserUntil==0) laserUntil=System.currentTimeMillis()+8000;
                if(bossMob!=null && bossMob.getVehicle()==null) laserUntil=0;
                if(flag("beacons",true)) updateBeacons(client);
            } else {beacons.clear();laserUntil=0;}
        }
    }
    private static boolean isNukekubi(ArmorStand stand) {
        if(!stand.isMarker() || !stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD)) return false;
        var profile=stand.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.PROFILE);
        if(profile==null) return false;
        for(var property:profile.partialProfile().properties().get("textures")) {
            try {
                String texture=new String(Base64.getDecoder().decode(property.value()),java.nio.charset.StandardCharsets.UTF_8);
                if(texture.contains("eb07594e2df273921a77c101d0bfdfa1115aebd5b9b2029eb49cceba9bdb4b3")) return true;
            } catch(IllegalArgumentException ignored) {}
        }
        return false;
    }
    private static void updateRift(Minecraft client) {
        unbrokenEffigies.clear();healNow=false;
        if(!SkyblockContext.area(client).equals("Stillgore Château")) return;
        healNow=flag("heal",true) && client.player.getHealth()<=
            2*(UnsClient.STATS.option("slayerHealThreshold",3,10)+1);
        if(!flag("effigies",true)) return;
        var board=client.level.getScoreboard();
        var objective=board.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
        if(objective==null) return;
        for(var entry:board.listPlayerScores(objective)) {
            var team=board.getPlayersTeam(entry.owner());
            if(team==null) continue;
            var prefix=team.getPlayerPrefix();var suffix=team.getPlayerSuffix();
            if(!(prefix.getString()+suffix.getString()).contains("Effigies")) continue;
            List<Component> parts=new ArrayList<>();
            parts.addAll(prefix.getSiblings());parts.addAll(suffix.getSiblings());
            for(int i=1;i<parts.size() && i<=EFFIGIES.size();i++) {
                var color=parts.get(i).getStyle().getColor();
                if(net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.GRAY).equals(color))
                    unbrokenEffigies.add(EFFIGIES.get(i-1));
            }
        }
    }
    private static void updateBeacons(Minecraft client) {
        BlockPos center=client.player.blockPosition();
        for(var pos:BlockPos.betweenClosed(center.offset(-8,-5,-8),center.offset(8,5,8))) {
            if(client.level.getBlockState(pos).is(Blocks.BEACON))
                beacons.putIfAbsent(pos.immutable(),System.currentTimeMillis());
        }
        beacons.keySet().removeIf(pos->!client.level.getBlockState(pos).is(Blocks.BEACON));
    }
    private static Entity nearest(Minecraft client,ArmorStand stand) {
        Entity best=null;double dist=Double.MAX_VALUE;
        for(var mob:client.level.getEntitiesOfClass(LivingEntity.class,stand.getBoundingBox().inflate(.9,2,.9),
                e->!(e instanceof ArmorStand) && e!=client.player && e.isAlive())) {
            double d=mob.distanceToSqr(stand);
            if(d<dist) {dist=d;best=mob;}
        }
        return best;
    }
    private static int attunement(ArmorStand boss,List<ArmorStand> stands) {
        for(var s:stands) if(s.distanceToSqr(boss)<6.25) {
            String n=s.getName().getString();
            if(n.contains("ASHEN")) return 0xff555555;
            if(n.contains("SPIRIT")) return 0xffffffff;
            if(n.contains("CRYSTAL")) return 0xff55ffff;
            if(n.contains("AURIC")) return 0xffffff55;
            if(n.contains("IMMUNE")) return 0xffff5555;
        }
        return 0;
    }
    private static void vampireIndicators(Minecraft client,ArmorStand boss,List<ArmorStand> stands) {
        String indicator="";
        if(flag("stake",true) && boss.getName().getString().contains("҉")) indicator="STAKE NOW";
        for(var s:stands) if(s.distanceToSqr(boss)<6.25) {
            String n=s.getName().getString();
            if(flag("mania",true) && n.contains("MANIA")) indicator="MANIA";
            if(flag("holyIce",true) && n.contains("TWINCLAWS")) indicator="HOLY ICE";
        }
        if(indicator.isEmpty()) {lastIndicator="";iceSince=0;return;}
        if(!indicator.equals(lastIndicator)) {lastIndicator=indicator;iceSince=System.currentTimeMillis();}
        if(!indicator.equals("HOLY ICE") || System.currentTimeMillis()-iceSince>=250)
            announce(indicator,indicator.equals("HOLY ICE")?0xff55ffff:0xffff5555);
    }
    private static double number(String s) {
        try {
            s=s.replace(",","").toLowerCase(Locale.ROOT);
            double mul=s.endsWith("m")?1000000:s.endsWith("k")?1000:1;
            if(mul!=1) s=s.substring(0,s.length()-1);
            return Double.parseDouble(s)*mul;
        } catch(NumberFormatException ex) {return 0;}
    }
    private static void announce(String text,int color) {
        long now=System.currentTimeMillis();
        if(!text.equals(notice) || now>=noticeUntil) {
            var client=Minecraft.getInstance();
            if(client.getSoundManager()!=null) client.getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value(),1f,0.7f));
        }
        notice=text;noticeUntil=now+1200;noticeColor=color;
    }
    private static int noticeColor;
    public static int glowColor(Entity entity) {
        return UnsClient.STATS.flag("slayer",false)?outlines.getOrDefault(entity,0)&0xffffff:0;
    }
    public static boolean allowChat(Component message,boolean overlay) {
        if(overlay || !UnsClient.STATS.flag("slayer",false) || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return true;
        String s=message.getString().strip();
        return !(flag("hideMiniChat",false) && s.matches("SLAYER MINI-BOSS .+ has spawned!"))
            && !(flag("hideShieldChat",false) && (s.equals("Your hit was reduced by Hellion Shield!") || s.matches("Strike using the \\w+ attunement on your dagger!")));
    }
    public static boolean allowSound(SoundInstance sound) {
        if(!UnsClient.STATS.flag("slayer",false) || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return true;
        String path=sound.getIdentifier().getPath(),area=SkyblockContext.area(Minecraft.getInstance());
        if(flag("muteWolf",false) && (area.equals("The Park") || area.equals("Village") || area.equals("Hub"))
            && path.startsWith("entity.wolf.")) return false;
        boolean crimson=Set.of("Crimson Isle","Stronghold","Smoldering Tomb","Blazing Volcano","Mage Outpost",
            "Barbarian Outpost","Burning Desert","Ashfang Arena").contains(area);
        if(flag("muteBlaze",false) && crimson && (path.startsWith("entity.blaze.") ||
            Set.of("entity.ghast.shoot","block.fire.ambient","block.lava.pop","entity.lightning_bolt.thunder","entity.lightning_bolt.impact").contains(path))) return false;
        if(flag("muteEnderman",false) && Set.of("The End","Dragon's Nest","Void Sepulture","Zealot Bruiser Hideout").contains(area)
            && path.startsWith("entity.enderman.")) return false;
        if(flag("muteSpider",false) && (crimson || area.equals("Spider's Den")) && quest!=TYPES.get(4)
            && (path.startsWith("entity.spider.") || Set.of("entity.bat.hurt","entity.silverfish.hurt",
            "entity.silverfish.death","entity.silverfish.ambient","entity.skeleton.ambient","entity.skeleton.death",
            "entity.skeleton.hurt","entity.skeleton.step").contains(path))) return false;
        return true;
    }
    public static void drawReward(GuiGraphicsExtractor g,AbstractContainerScreen<?> screen,Slot slot) {
        if(!UnsClient.STATS.flag("slayer",false) || !flag("rewards",true) ||
            !screen.getTitle().getString().endsWith("Slayer LVL Rewards") || !slot.hasItem()) return;
        var lore=slot.getItem().get(DataComponents.LORE);
        if(lore!=null && !lore.lines().isEmpty() &&
            lore.lines().getLast().getString().equals("Click to claim rewards!"))
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0x6655ff55);
    }
    public static void chat(String raw) {
        var client=Minecraft.getInstance();
        if(client.player==null || !UnsClient.STATS.flag("slayer",false) || !SkyblockContext.onSkyblock(client)) return;
        String s=raw.strip();
        var xp=XP.matcher(s);
        if(xp.matches()) {
            String key="slayerXp."+xp.group(1);
            UnsClient.STATS.setTextOption(key,xp.group(2)+":"+(xp.group(3)==null?"0":xp.group(3).replace(",","")));
            UnsClient.STATS.save();
        }
        boolean killed=s.equals("NICE! SLAYER BOSS SLAIN!") || s.equals("SLAYER QUEST COMPLETE!");
        boolean failed=s.equals("Your Slayer Quest has been cancelled!") || s.equals("SLAYER QUEST FAILED!");
        if(killed && spawnTime>0 && flag("timer",true) && quest!=null) {
            long ms=System.currentTimeMillis()-spawnTime;
            String key="slayerBest."+quest.boss+"."+tier;
            long best;
            try {best=Long.parseLong(UnsClient.STATS.textOption(key,"0"));} catch(NumberFormatException ex) {best=0;}
            boolean pb=best>0 && ms<best;
            client.player.sendSystemMessage(Component.literal("[Uns] Slayer slain in "+String.format(Locale.ROOT,"%.2fs",ms/1000d)+(pb?" · New personal best!":"")).withStyle(ChatFormatting.GOLD));
            if(best==0 || pb) {UnsClient.STATS.setTextOption(key,Long.toString(ms));UnsClient.STATS.save();}
        }
        if((killed && flag("callKill",false) || failed && flag("callFail",true)) && quest!=TYPES.get(5))
            client.player.sendSystemMessage(Component.literal("[Uns] Click to call Maddox").withStyle(style->
                style.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/call slayer"))));
        if(killed || failed) {spawnTime=0;bossStand=null;bossMob=null;outlines.clear();}
        if(s.startsWith("SLAYER MINI-BOSS") && flag("miniAlert",true)) announce("SLAYER MINI-BOSS",0xffff5555);
    }
    public static int sendBest(String alias) {
        String[] aliases={"revenant","tarantula","sven","voidgloom","demonlord","vampire"};
        var player=Minecraft.getInstance().player;
        if(player==null) return 0;
        for(int i=0;i<aliases.length;i++) if(aliases[i].equals(alias)) {
            Type type=TYPES.get(i);
            for(int t=TIERS.length-1;t>=0;t--) {
                String value=UnsClient.STATS.textOption("slayerBest."+type.boss+"."+t,"0");
                try {
                    long ms=Long.parseLong(value);
                    if(ms>0) {
                        player.sendSystemMessage(Component.literal("[Uns] "+type.boss+" "+TIERS[t]+": "+
                            String.format(Locale.ROOT,"%.2fs",ms/1000d)).withStyle(ChatFormatting.AQUA));
                        return 1;
                    }
                } catch(NumberFormatException ignored) {}
            }
            player.sendSystemMessage(Component.literal("[Uns] No saved time for "+type.boss).withStyle(ChatFormatting.GRAY));
            return 1;
        }
        return 0;
    }
    public static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        if(!UnsClient.STATS.flag("slayer",false) || Minecraft.getInstance().gui.screen()!=null) return;
        var font=Minecraft.getInstance().font;int w=g.guiWidth();
        for(var pos:unbrokenEffigies)
            CommissionMarkers.drawWaypoint(g,"Effigy",pos.getX(),pos.getY(),pos.getZ(),0xffff5555);
        if(healNow) g.text(font,"HEAL NOW",(w-font.width("HEAL NOW"))/2,g.guiHeight()/3,0xffff5555,true);
        if(quest==null) return;
        if(flag("hud",true)) {
            String text=quest.boss+(tier>=0?" "+TIERS[tier]:"");
            int x=8,y=42;
            int typeIndex=TYPES.indexOf(quest);
            String progress="";
            try {
                String[] data=UnsClient.STATS.textOption("slayerXp."+FRIENDLY[typeIndex],"").split(":");
                int level=Integer.parseInt(data[0]),remaining=Integer.parseInt(data[1]);
                if(level>=0 && level<MILESTONES[typeIndex].length) {
                    int target=MILESTONES[typeIndex][level];
                    int base=level==0?0:MILESTONES[typeIndex][level-1];
                    progress="XP "+Math.max(0,target-base-remaining)+"/"+(target-base);
                    if(tier>=0) progress+=" · "+(int)Math.ceil(remaining/(double)TIER_XP[tier])+" bosses";
                } else if(level>=MILESTONES[typeIndex].length) progress="XP maxed";
            } catch(RuntimeException ignored) {}
            int width=Math.max(font.width(text),font.width(progress))+16,height=progress.isEmpty()?22:35;
            g.fill(x,y,x+width,y+height,0xd91c2033);
            g.fill(x,y,x+2,y+height,0xffa997ff);
            g.text(font,text,x+8,y+7,0xffeef0ff,false);
            if(!progress.isEmpty()) g.text(font,progress,x+8,y+21,0xffb6a7ff,false);
        }
        if(flag("bossBar",true) && spawned && bossStand!=null && maxHealth>0) {
            int x=w/2-91,y=12;float ratio=(float)Math.max(0,Math.min(1,current/maxHealth));
            g.fill(x,y,x+182,y+5,0xff333349);
            g.fill(x,y,x+Math.round(182*ratio),y+5,0xffec68ac);
            String label=bossStand.getName().getString();
            g.text(font,label,(w-font.width(label))/2,y-10,0xffeef0ff,true);
        }
        if(System.currentTimeMillis()<noticeUntil && !notice.isEmpty()) {
            var pose=g.pose();pose.pushMatrix();pose.translate(w/2f,g.guiHeight()*.34f);pose.scale(1.8f,1.8f);
            g.text(font,notice,-font.width(notice)/2,0,noticeColor,true);pose.popMatrix();
        }
        if(flag("beacons",true)) for(var entry:beacons.entrySet()) {
            var p=entry.getKey();
            double remaining=Math.max(0,5-(System.currentTimeMillis()-entry.getValue())/1000d);
            CommissionMarkers.drawWaypoint(g,String.format(Locale.ROOT,"Beacon %.1fs",remaining),p.getX(),p.getY(),p.getZ(),0xffff5555);
        }
        if(flag("laser",true) && laserUntil>System.currentTimeMillis() && bossMob!=null)
            CommissionMarkers.drawWaypoint(g,String.format(Locale.ROOT,"Laser %.1fs",(laserUntil-System.currentTimeMillis())/1000d),
                bossMob.getX(),bossMob.getY(),bossMob.getZ(),0xff55ffff);
    }
}
