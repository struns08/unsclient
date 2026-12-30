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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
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
    static final int HUD_WIDTH=164,HUD_HEIGHT=82;
    static final int BOSS_HUD_WIDTH=280,BOSS_HUD_HEIGHT=42;
    private static final int TEXTURE_DENSITY=4;
    private static final DashboardTexture HUD_TEXTURE=new DashboardTexture("slayer_hud");
    private static final SmoothCanvas HUD_CANVAS=new SmoothCanvas();
    private static final DashboardTexture BOSS_TEXTURE=new DashboardTexture("slayer_boss_health");
    private static final SmoothCanvas BOSS_CANVAS=new SmoothCanvas();
    private static String hudSignature="",bossSignature="";
    private record Type(String boss, String[][] minis, int[] health, int[] xpPerTier, EntityType<?> mobType) {
        boolean isMini(String name, int tier) {
            if (tier < 2 || tier > 4) return false;
            for (String mini : minis[tier - 2]) if (name.contains(mini)) return true;
            return false;
        }
        boolean matchesBossName(String name) {
            return name.contains(boss) || this == TYPES.get(0) && name.contains("Atoned Horror")
                || this == TYPES.get(1) && name.contains("Conjoined Brood")
                || this == TYPES.get(5) && name.contains("Bloodfiend");
        }
    }
    private static final List<Type> TYPES=List.of(
        new Type("Revenant Horror",new String[][]{{"Revenant Sycophant"},{"Revenant Champion","Deformed Revenant"},{"Atoned Champion","Atoned Revenant"}},new int[]{500,20000,400000,1500000,10000000},new int[]{5,25,100,500,1500},EntityTypes.ZOMBIE),
        new Type("Tarantula Broodfather",new String[][]{{"Tarantula Vermin"},{"Tarantula Beast","Mutant Tarantula"},{"Primordial Jockey","Primordial Viscount"}},new int[]{750,30000,900000,2400000,10000000},new int[]{5,25,100,500,1500},EntityTypes.SPIDER),
        new Type("Sven Packmaster",new String[][]{{"Pack Enforcer"},{"Sven Follower","Sven Alpha","Follower Soul","Primal Soul"},{}},new int[]{2000,40000,750000,2000000},new int[]{5,25,100,500,1500},EntityTypes.WOLF),
        new Type("Voidgloom Seraph",new String[][]{{"Voidling Devotee"},{"Voidling Radical","Voidcrazed Maniac"},{}},new int[]{300000,12000000,50000000,210000000},new int[]{5,25,100,500,1500},EntityTypes.ENDERMAN),
        new Type("Inferno Demonlord",new String[][]{{"Flare Demon"},{"Kindleheart Demon","Burningsoul Demon"},{}},new int[]{2500000,10000000,45000000,150000000},new int[]{5,25,100,500,1500},EntityTypes.BLAZE),
        new Type("Riftstalker Bloodfiend",new String[][]{{},{},{ }},new int[]{625,1100,1800,2400,3000},new int[]{10,25,60,120,150},EntityTypes.PLAYER)
    );
    private static final Pattern HEALTH=Pattern.compile("([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\s*[❤♥\\uE010]");
    private static final Pattern VOIDGLOOM_HITS=Pattern.compile("(?i)\\b([\\d,]+)\\s+Hits?\\s*$");
    private static final int[] VOIDGLOOM_MAX_HITS={15,30,60,100};
    private static int shieldHits=-1,shieldMax;
    private static final Pattern XP=Pattern.compile("(Zombie|Spider|Wolf|Enderman|Blaze|Vampire) Slayer LVL ([0-9]) - (?:Next LVL in ([\\d,]+) XP!|LVL MAXED OUT!)");
    private static final Pattern COMBAT_XP=Pattern.compile("\\+([\\d,.]+[kKmM]?)\\s+Combat\\b",Pattern.CASE_INSENSITIVE);
    private static final String[] FRIENDLY={"Zombie","Spider","Wolf","Enderman","Blaze","Vampire"};
    private static final int[][] MILESTONES={
        {5,15,200,1000,5000,20000,100000,400000,1000000},
        {5,25,200,1000,5000,20000,100000,400000,1000000},
        {10,30,250,1500,5000,20000,100000,400000,1000000},
        {10,30,250,1500,5000,20000,100000,400000,1000000},
        {10,30,250,1500,5000,20000,100000,400000,1000000},
        {20,75,240,840,2400}
    };
    private static final String[] TIERS={"I","II","III","IV","V"};
    private static final Map<Entity,Integer> outlines=new IdentityHashMap<>();
    private static Type quest;
    private static int tier=-1,ticks;
    private static boolean spawned;
    private static long spawnTime,noticeUntil,iceSince,lastQuestSeen;
    private static Object slayerWorld;
    private static String notice="",lastIndicator="";
    private static final Set<UUID> seenMinis=new HashSet<>();
    private static final Map<BlockPos,Long> beacons=new HashMap<>();
    private static long laserUntil;
    private static boolean hadBeacon,healNow;
    private static boolean hideFinishedQuest;
    private static final List<BlockPos> EFFIGIES=List.of(new BlockPos(150,79,95),new BlockPos(193,93,119),
        new BlockPos(235,110,147),new BlockPos(293,96,134),new BlockPos(262,99,94),new BlockPos(240,129,118));
    private static final Set<BlockPos> unbrokenEffigies=new HashSet<>();
    private static ArmorStand bossStand;
    private static Entity bossMob;
    private static double current,maxHealth;
    private static final int[][] SPAWN_COMBAT_XP={
        {100,1000,2500,5000,10000}, {250,650,1500,3000,10000},
        {750,2000,5000,10000,-1}, {2750,6600,11000,22000},
        {6000,10000,14000,28000}, {-1,-1,-1,-1,-1}
    };
    private static double combatXpProgress,combatXpAverage;
    private static int combatXpSamples;
    private static String lastCombatMessage="";
    private static long lastCombatAt;
    private Slayers() {}
    private static boolean flag(String key,boolean fallback) {return UnsClient.STATS.flag("slayer."+key,fallback);}
    private static final String[] COMMON_LOCATIONS={"Hub","Village","The Park","Spider's Den","The End","Dragon's Nest",
        "Void Sepulture","Crimson Isle","Stronghold","Smoldering Tomb","Blazing Volcano","Mage Outpost",
        "Barbarian Outpost","Burning Desert","Ashfang Arena","Dwarven Mines","Crystal Hollows","Stillgore Château"};
    static String locationKeyForConfig(String location) {return location.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_");}
    static String[] commonLocations() {return COMMON_LOCATIONS.clone();}
    static boolean locationEnabled(Minecraft client) {
        return SlayerLocations.enabled(client);
    }
    private static int highlightColor() {
        return VisualFeatures.color(UnsClient.STATS.option("slayerColor",7,VisualFeatures.PALETTE.length));
    }
    private static void reset() {
        quest=null;tier=-1;spawned=false;spawnTime=0;bossStand=null;bossMob=null;
        current=maxHealth=0;outlines.clear();seenMinis.clear();beacons.clear();laserUntil=0;hadBeacon=false;lastIndicator="";iceSince=0;notice="";
        shieldHits=-1;shieldMax=0;
        combatXpProgress=combatXpAverage=0;combatXpSamples=0;lastCombatMessage="";lastCombatAt=0;
    }
    public static void tick(Minecraft client) {
        if(!UnsClient.STATS.flag("slayer",false) || client.player==null || !SkyblockContext.onSkyblock(client)
            || !locationEnabled(client)) {
            reset();hideFinishedQuest=false;unbrokenEffigies.clear();healNow=false;return;
        }
        if(slayerWorld!=client.level) {reset();hideFinishedQuest=false;slayerWorld=client.level;}
        updateRift(client);
        Type next=null;int nextTier=-1;boolean nextSpawn=false,nextFinished=false;
        for(String line:SkyblockContext.scoreboardLines(client)) {
            String normalized=line.toLowerCase(Locale.ROOT);
            if(normalized.equals("slay the boss!")) nextSpawn=true;
            if(SlayerMessages.completed(line) || normalized.contains("slayer quest complete") || normalized.contains("slayer boss slain")
                || normalized.contains("claim slayer xp") || normalized.contains("claim the slayer xp")
                || normalized.contains("slayer quest") && (normalized.contains("complete")
                    || normalized.contains("slain") || normalized.contains("finished") || normalized.contains("claim")
                    || normalized.contains("boss") && normalized.contains("dead"))
                || normalized.contains("slayer") && normalized.contains("slain")) nextFinished=true;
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
        if(nextFinished) {
            completeEncounter(client,true,false);
            hideFinishedQuest=true;bossStand=null;bossMob=null;spawned=false;outlines.clear();
            return;
        }
        if(next!=null) lastQuestSeen=System.currentTimeMillis();
        else if(spawnTime>0 && System.currentTimeMillis()-lastQuestSeen<1500) {next=quest;nextTier=tier;nextSpawn=spawned;}
        if(next==null) {
            if(quest!=null) reset();
            hideFinishedQuest=false;
            return;
        }
        if(hideFinishedQuest) return;
        if(next!=quest || nextTier!=tier) {reset();quest=next;tier=nextTier;}
        if(quest==null) return;
        boolean trackedBoss=bossStand!=null && bossStand.isAlive() && !bossStand.getName().getString().endsWith(" 0❤");
        if(nextSpawn && !spawned && spawnTime==0) {spawnTime=System.currentTimeMillis();if(flag("bossAlert",true)) announce("SLAYER BOSS SPAWNED",0xffff5555);}
        if(!nextSpawn && spawned && !trackedBoss) {bossStand=null;bossMob=null;current=maxHealth=0;lastIndicator="";beacons.clear();laserUntil=0;}
        spawned=nextSpawn || trackedBoss;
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
            if(quest.matchesBossName(name) && !name.endsWith(" 0❤")) {
                boolean owned=client.level.getEntitiesOfClass(ArmorStand.class,stand.getBoundingBox().inflate(1.5,2,1.5),
                    s->s.getName().getString().contains(client.getUser().getName())).size()>0;
                if(owned) found=stand;
            }
            if(quest.isMini(name,tier)) {
                Entity mob=nearest(client,stand);
            if(mob!=null && flag("miniGlow",true)) outlines.put(mob,highlightColor());
                nearbyMinis.add(stand.getUUID());
                if(flag("miniAlert",true) && stand.distanceToSqr(client.player)<15*15 && !seenMinis.contains(stand.getUUID()))
                    announce(flag("miniName",false)?name:"SLAYER MINI-BOSS",0xffff5555);
            }
        }
        seenMinis.clear();seenMinis.addAll(nearbyMinis);
        if(found!=null && !spawned) {
            spawned=true;
            if(spawnTime==0) {
                spawnTime=System.currentTimeMillis();
                if(flag("bossAlert",true)) announce("SLAYER BOSS SPAWNED",0xffff5555);
            }
        }
        bossStand=found;bossMob=found==null?null:nearest(client,found);
        if(bossMob!=null && flag("bossGlow",true)) outlines.put(bossMob,highlightColor());
        current=maxHealth=0;shieldHits=-1;shieldMax=0;
        if(found!=null) {
            var m=HEALTH.matcher(found.getName().getString());
            if(m.find()) {current=number(m.group(1));maxHealth=number(m.group(2));}
            if(quest==TYPES.get(3)) {
                var hits=VOIDGLOOM_HITS.matcher(found.getName().getString().replaceAll("§.","").strip());
                if(hits.find()) {
                    shieldHits=Integer.parseInt(hits.group(1).replace(",",""));
                    shieldMax=Math.max(shieldHits,VOIDGLOOM_MAX_HITS[Math.clamp(tier,0,3)]);
                }
            }
            if(found.getName().getString().contains("Conjoined Brood")) maxHealth=20_000_000;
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
        Entity best=null;double dist=Double.MAX_VALUE;int ageDelta=Integer.MAX_VALUE;
        String standName=stand.getName().getString();
        EntityType<?> wanted=quest==null?null:quest.mobType;
        if(quest==TYPES.get(1) && standName.contains("Primordial Jockey")) wanted=EntityTypes.SKELETON;
        if(quest==TYPES.get(1) && standName.contains("Primordial Viscount")) wanted=EntityTypes.CAVE_SPIDER;
        final EntityType<?> expected=wanted;
        for(var mob:client.level.getEntitiesOfClass(LivingEntity.class,stand.getBoundingBox().inflate(.9,2,.9),
                e->!(e instanceof ArmorStand) && e!=client.player && e.isAlive()
                    && (expected==null || e.getType()==expected))) {
            double d=mob.distanceToSqr(stand);
            int age=Math.abs(mob.tickCount-stand.tickCount);
            if(age<ageDelta || age==ageDelta && d<dist) {ageDelta=age;dist=d;best=mob;}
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
        return UnsClient.STATS.flag("slayer",false) && locationEnabled(Minecraft.getInstance())
            ?outlines.getOrDefault(entity,0)&0xffffff:0;
    }
    public static boolean allowChat(Component message,boolean overlay) {
        if(overlay || !UnsClient.STATS.flag("slayer",false) || !SkyblockContext.onSkyblock(Minecraft.getInstance())
            || !locationEnabled(Minecraft.getInstance())) return true;
        String s=message.getString().strip();
        return !(flag("hideMiniChat",false) && s.matches("SLAYER MINI-BOSS .+ has spawned!"))
            && !(flag("hideShieldChat",false) && (s.equals("Your hit was reduced by Hellion Shield!") || s.matches("Strike using the \\w+ attunement on your dagger!")));
    }
    static boolean isMiniBossChat(Component message) {
        return message.getString().strip().startsWith("SLAYER MINI-BOSS")
            && UnsClient.STATS.flag("slayer",false) && locationEnabled(Minecraft.getInstance());
    }
    public static boolean allowSound(SoundInstance sound) {
        if(!UnsClient.STATS.flag("slayer",false) || !SkyblockContext.onSkyblock(Minecraft.getInstance())
            || !locationEnabled(Minecraft.getInstance())) return true;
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
        if(!UnsClient.STATS.flag("slayer",false) || !locationEnabled(Minecraft.getInstance()) || !flag("rewards",true) ||
            !screen.getTitle().getString().endsWith("Slayer LVL Rewards") || !slot.hasItem()) return;
        var lore=slot.getItem().get(DataComponents.LORE);
        if(lore!=null && !lore.lines().isEmpty() &&
            lore.lines().getLast().getString().equals("Click to claim rewards!"))
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0x6655ff55);
    }
    public static void chat(String raw) {
        if(ActualGameChat.isPlayerMessage(raw)) return;
        var client=Minecraft.getInstance();
        if(client.player==null || !UnsClient.STATS.flag("slayer",false) || !SkyblockContext.onSkyblock(client)
            || !locationEnabled(client)) return;
        String s=SlayerMessages.clean(raw);
        if(slayerWorld!=client.level) {reset();hideFinishedQuest=false;slayerWorld=client.level;}
        if(s.contains("SLAYER QUEST STARTED!")) hideFinishedQuest=false;
        if(SlayerMessages.spawned(s) && quest!=null && spawnTime==0) {
            spawnTime=System.currentTimeMillis();spawned=true;hideFinishedQuest=false;
            if(flag("bossAlert",true)) announce("SLAYER BOSS SPAWNED",0xffff5555);
        }
        var xp=XP.matcher(s);
        if(xp.matches()) {
            String key="slayerXp."+xp.group(1);
            UnsClient.STATS.setTextOption(key,xp.group(2)+":"+(xp.group(3)==null?"0":xp.group(3).replace(",","")));
            UnsClient.STATS.save();
        }
        String lower=s.toLowerCase(Locale.ROOT);
        boolean killed=SlayerMessages.completed(s);
        boolean failed=SlayerMessages.failed(s);
        completeEncounter(client,killed,failed);
        if(s.startsWith("SLAYER MINI-BOSS") && flag("miniAlert",true)) announce("SLAYER MINI-BOSS",0xffff5555);
    }
    private static void completeEncounter(Minecraft client,boolean killed,boolean failed) {
        if((!killed && !failed) || hideFinishedQuest) return;
        if(killed && spawnTime>0 && flag("timer",true) && quest!=null) {
            long ms=Math.max(1,System.currentTimeMillis()-spawnTime);
            String key="slayerBest."+quest.boss+"."+tier;
            long best;
            try {best=Long.parseLong(UnsClient.STATS.textOption(key,"0"));} catch(NumberFormatException ex) {best=0;}
            boolean pb=best>0 && ms<best;
            var slain=ChatMessages.prefix()
                .append(Component.literal("Slayer slain in ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(String.format(Locale.ROOT,"%.2fs",ms/1000d)).withStyle(ChatFormatting.GREEN));
            if(pb) slain.append(Component.literal("! ").withStyle(ChatFormatting.GREEN))
                .append(Component.literal("NEW PERSONAL BEST!").withStyle(ChatFormatting.GREEN));
            else slain.append(Component.literal("!").withStyle(ChatFormatting.GREEN));
            client.player.sendSystemMessage(ChatMessages.divider());
            client.player.sendSystemMessage(slain);
            client.player.sendSystemMessage(ChatMessages.divider());
            if(best==0 || pb) {UnsClient.STATS.setTextOption(key,Long.toString(ms));UnsClient.STATS.save();}
        }
        if(quest!=null && (killed && flag("callKill",false) || failed && flag("callFail",true)) && quest!=TYPES.get(5))
            client.player.sendSystemMessage(ChatMessages.prefix().append(Component.literal("Click to call Maddox")
                .withStyle(style->style.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/call slayer")))));
        if(killed || failed) {spawnTime=0;bossStand=null;bossMob=null;outlines.clear();combatXpProgress=combatXpAverage=0;combatXpSamples=0;spawned=false;hideFinishedQuest=true;}
        current=maxHealth=0;shieldHits=-1;shieldMax=0;beacons.clear();laserUntil=0;hadBeacon=false;healNow=false;lastIndicator="";
    }

    public static void actionBar(String raw) {
        if(quest==null || spawned || hideFinishedQuest || !UnsClient.STATS.flag("slayer",false)
            || !SkyblockContext.onSkyblock(Minecraft.getInstance()) || !locationEnabled(Minecraft.getInstance())) return;
        String clean=raw.replaceAll("§.","").strip();
        var match=COMBAT_XP.matcher(clean);
        if(!match.find()) return;
        long now=System.currentTimeMillis();
        if(clean.equals(lastCombatMessage) && now-lastCombatAt<150) return;
        double gain=number(match.group(1));
        if(gain<=0) return;
        lastCombatMessage=clean;lastCombatAt=now;
        combatXpProgress+=gain;combatXpSamples++;
        combatXpAverage+= (gain-combatXpAverage)/combatXpSamples;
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
                        player.sendSystemMessage(ChatMessages.prefix().append(Component.literal(type.boss+" "+TIERS[t]+": "+
                            String.format(Locale.ROOT,"%.2fs",ms/1000d)).withStyle(ChatFormatting.AQUA)));
                        return 1;
                    }
                } catch(NumberFormatException ignored) {}
            }
            player.sendSystemMessage(ChatMessages.prefix().append(Component.literal("No saved time for "+type.boss).withStyle(ChatFormatting.GRAY)));
            return 1;
        }
        return 0;
    }
    public static void render(GuiGraphicsExtractor g,DeltaTracker delta) {
        if(!UnsClient.STATS.flag("slayer",false) || Minecraft.getInstance().gui.screen()!=null
            || !locationEnabled(Minecraft.getInstance())) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        int w=g.guiWidth();
        for(var pos:unbrokenEffigies)
            CommissionMarkers.drawWaypoint(g,"Effigy",pos.getX(),pos.getY(),pos.getZ(),0xffff5555);
        if(healNow) HudFont.center(g,HudFont.text("HEAL NOW"),w/2,g.guiHeight()/3,0xffff5555,true);
        if(flag("hud",true) && quest!=null && !hideFinishedQuest) drawHud(g,hudBounds(w,g.guiHeight()),false);
        if(flag("bossBar",true) && bossStand!=null && maxHealth>0)
            drawBossHealth(g,bossHealthBounds(w,g.guiHeight()),false);
        if(System.currentTimeMillis()<noticeUntil && !notice.isEmpty()) {
            var pose=g.pose();pose.pushMatrix();pose.translate(w/2f,g.guiHeight()*.34f);pose.scale(1.8f,1.8f);
            HudFont.center(g,HudFont.text(notice),0,0,noticeColor,true);pose.popMatrix();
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

    static HudLayout.Bounds hudBounds(int screenW,int screenH) {
        return HudLayout.bounds(7,screenW,screenH,HUD_WIDTH,HUD_HEIGHT);
    }
    static HudLayout.Bounds bossHealthBounds(int screenW,int screenH) {
        return HudLayout.bounds(8,screenW,screenH,BOSS_HUD_WIDTH,BOSS_HUD_HEIGHT);
    }

    static void renderPreview(GuiGraphicsExtractor g,HudLayout.Bounds bounds) {
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        drawHud(g,bounds,true);
    }
    static void renderBossPreview(GuiGraphicsExtractor g,HudLayout.Bounds bounds) {
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        drawBossHealth(g,bounds,true);
    }

    private static void drawHud(GuiGraphicsExtractor g,HudLayout.Bounds bounds,boolean preview) {
        HudStyle.use(20);
        int width=HUD_WIDTH,height=HUD_HEIGHT;
        String title=preview?"Revenant Horror III":quest.boss+(tier>=0?" "+TIERS[tier]:"");
        String xp=preview?"44.5k / 400k":slayerXpProgress();
        String levelUp=preview?"28 bosses":bossesUntilLevel();
        int accent=VisualFeatures.color(UnsClient.STATS.option("slayerColor",7,VisualFeatures.PALETTE.length));
        String signature=accent+"|"+HudStyle.design();
        if(!signature.equals(hudSignature)) {
            int density=TEXTURE_DENSITY;
            HUD_TEXTURE.resize(width*density,height*density);
            HUD_CANVAS.begin(HUD_TEXTURE.pixels(),width*density,height*density,density);
            HudStyle.panel(HUD_CANVAS,width,height,accent,"sword");
            HUD_CANVAS.round(5,43,width-10,17,4,0x0effffff);
            HUD_CANVAS.end();HUD_TEXTURE.upload();hudSignature=signature;
        }
        HUD_TEXTURE.draw(g,bounds.x(),bounds.y(),bounds.width(),bounds.height());
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(bounds.x(),bounds.y());
        pose.scale(bounds.width()/(float)width,bounds.height()/(float)height);
        HudFont.draw(g,Minecraft.getInstance().font,HudFont.bold("SLAYER QUEST"),HudStyle.TITLE_X,9,accent,false);
        drawFitted(g,HudFont.text(title),9,29,width-18,Ui.TEXT);
        drawStat(g,"SLAYER XP",xp,48);
        drawStat(g,"LEVEL UP IN",levelUp,66);
        pose.popMatrix();
    }

    private static void drawBossHealth(GuiGraphicsExtractor g,HudLayout.Bounds bounds,boolean preview) {
        HudStyle.use(20);
        int width=BOSS_HUD_WIDTH,height=BOSS_HUD_HEIGHT;
        boolean hitPhase=!preview && shieldHits>=0 && quest==TYPES.get(3);
        String hp=preview?"248K / 400K HP":hitPhase?shieldHits+" / "+shieldMax+" HITS":formatNumber(current)+" / "+formatNumber(maxHealth)+" HP";
        String bossName=preview?"[Lv137] Revenant Horror III":bossDisplayName();
        int accent=VisualFeatures.color(UnsClient.STATS.option("slayerColor",7,VisualFeatures.PALETTE.length));
        float ratio=preview?.62f:hitPhase?shieldHits/(float)Math.max(1,shieldMax):(float)Math.max(0,Math.min(1,current/maxHealth));
        boolean background=flag("bossBarBackground",true);
        String signature=ratio+"/"+accent+"/"+background+"/"+HudStyle.design();
        if(!signature.equals(bossSignature)) {
            int density=TEXTURE_DENSITY;
            BOSS_TEXTURE.resize(width*density,height*density);
            BOSS_CANVAS.begin(BOSS_TEXTURE.pixels(),width*density,height*density,density);
            if(background) HudStyle.frame(BOSS_CANVAS,width,height,accent);
            else BOSS_CANVAS.round(9,24,width-18,8,4,0x99060912);
            HudStyle.meter(BOSS_CANVAS,9,24,width-18,8,ratio,accent);
            for(int i=1;i<4;i++) BOSS_CANVAS.fill(9+(width-18)*i/4f,24,1,8,0x65080b12);
            BOSS_CANVAS.end();BOSS_TEXTURE.upload();bossSignature=signature;
        }
        BOSS_TEXTURE.draw(g,bounds.x(),bounds.y(),bounds.width(),bounds.height());
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(bounds.x(),bounds.y());
        pose.scale(bounds.width()/(float)width,bounds.height()/(float)height);
        var font=Minecraft.getInstance().font;
        var health=HudFont.bold(hp);
        int hpX=width-9-font.width(health);
        drawFitted(g,HudFont.text(bossName),9,9,hpX-17,Ui.TEXT);
        HudFont.draw(g,font,health,hpX,9,background?Ui.mix(accent,Ui.TEXT,.45f):Ui.TEXT,!background);
        pose.popMatrix();
    }

    private static String slayerXpProgress() {
        if(quest==null) return "";
        int typeIndex=TYPES.indexOf(quest);
        try {
            String[] data=UnsClient.STATS.textOption("slayerXp."+FRIENDLY[typeIndex],"").split(":");
            int level=Integer.parseInt(data[0]),remaining=Integer.parseInt(data[1]);
            if(level>=MILESTONES[typeIndex].length) return "MAX";
            if(level<0) return "—";
            int target=MILESTONES[typeIndex][level];
            int base=level==0?0:MILESTONES[typeIndex][level-1];
            return formatNumber(Math.max(0,target-base-remaining))+" / "+formatNumber(target-base);
        } catch(RuntimeException ignored) { return "—"; }
    }

    private static String bossesUntilLevel() {
        if(quest==null || tier<0) return "—";
        int typeIndex=TYPES.indexOf(quest);
        try {
            String[] data=UnsClient.STATS.textOption("slayerXp."+FRIENDLY[typeIndex],"").split(":");
            int level=Integer.parseInt(data[0]),remaining=Integer.parseInt(data[1]);
            if(level>=MILESTONES[typeIndex].length) return "MAX";
            return (int)Math.ceil(remaining/(double)quest.xpPerTier[tier])+" bosses";
        } catch(RuntimeException ignored) { return "—"; }
    }

    private static String bossDisplayName() {
        if(quest==null) return "SLAYER BOSS";
        // Hypixel nameplates include custom-font glyphs that decode as '?'. Use
        // the tracked quest identity so every boss name stays clean and readable.
        return quest.boss+(tier>=0 && tier<TIERS.length?" "+TIERS[tier]:"");
    }

    private static String killEstimate() {
        if(quest==null || tier<0) return "Quest active · boss progress pending";
        int typeIndex=TYPES.indexOf(quest);
        if(typeIndex>=SPAWN_COMBAT_XP.length || tier>=SPAWN_COMBAT_XP[typeIndex].length
            || SPAWN_COMBAT_XP[typeIndex][tier]<=0) return "—";
        if(combatXpSamples==0 || combatXpAverage<=0) return "—";
        double remaining=Math.max(0,SPAWN_COMBAT_XP[typeIndex][tier]-combatXpProgress);
        return remaining==0?"NEXT":"≈ "+(int)Math.ceil(remaining/combatXpAverage);
    }

    private static String spawnProgress() {
        if(quest==null || tier<0) return "Quest progress unavailable";
        int typeIndex=TYPES.indexOf(quest);
        if(typeIndex>=SPAWN_COMBAT_XP.length || tier>=SPAWN_COMBAT_XP[typeIndex].length
            || SPAWN_COMBAT_XP[typeIndex][tier]<=0) return "—";
        return formatNumber(Math.min(combatXpProgress,SPAWN_COMBAT_XP[typeIndex][tier]))+
            " / "+formatNumber(SPAWN_COMBAT_XP[typeIndex][tier]);
    }

    private static void drawStat(GuiGraphicsExtractor g,String name,String value,int y) {
        var font=Minecraft.getInstance().font;
        var label=HudFont.text(name);
        var amount=HudFont.bold(value);
        HudFont.draw(g,font,label,9,y,0xffd0d0d0,false);
        int left=Math.max(15+font.width(label),HUD_WIDTH-9-font.width(amount));
        drawFitted(g,amount,left,y,HUD_WIDTH-9-left,Ui.ACCENT2);
    }

    private static void drawFitted(GuiGraphicsExtractor g,Component text,int x,int y,int space,int color) {
        if(space<=0) return;
        var font=Minecraft.getInstance().font;
        float scale=Math.min(1f,space/(float)Math.max(1,font.width(text)));
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(x,y+4*(1-scale));
        pose.scale(scale,scale);
        HudFont.draw(g,font,text,0,0,color,false);
        pose.popMatrix();
    }

    private static String formatNumber(double value) {
        if(value>=1_000_000) return String.format(Locale.ROOT,"%.1fm",value/1_000_000d);
        if(value>=100_000) return String.format(Locale.ROOT,"%.0fk",value/1_000d);
        if(value>=10_000) return String.format(Locale.ROOT,"%.1fk",value/1_000d);
        return String.format(Locale.ROOT,"%,.0f",value);
    }
}
