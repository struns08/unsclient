package dev.uns.client;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** SkyHanni's Diana message formats, creature names, drop whitelist and Hub warp offsets. */
final class DianaRules {
    static final List<String> MOBS=List.of("Gaia Construct","Minotaur","Minos Champion","Siamese Lynxes","Minos Hunter","Cretan Bull","Harpy","Stranded Nymph","Sphinx","Minos Inquisitor","King Minos","Manticore");
    static final List<String> RARE=List.of("Sphinx","Minos Inquisitor","King Minos","Manticore");
    static final Set<String> DROPS=Set.of(
        "ANCIENT_CLAW","ANTIQUE_REMEDIES","CROCHET_TIGER_PLUSHIE","CROWN_OF_GREED",
        "DAEDALUS_STICK","DWARF_TURTLE_SHELMET","ENCHANTED_ANCIENT_CLAW","ENCHANTED_GOLD",
        "ENCHANTED_IRON","GRIFFIN_FEATHER","MINOS_RELIC","SKYBLOCK_COIN",
        "ULTIMATE_CHIMERA;1","WASHED_UP_SOUVENIR","HILT_OF_REVELATIONS","CRETAN_URN",
        "MANTI_CORE","SHIMMERING_WOOL","BRAIN_FOOD","FABLED_STINGER",
        "DYE_MYTHOLOGICAL","MYTHOS_FRAGMENT","ATTRIBUTE_SHARD_BIG_GAME_HUNTER;1","ATTRIBUTE_SHARD_KING_OF_GREED;1",
        "ATTRIBUTE_SHARD_MYTHOLOGICAL_FORTUNE;1","ATTRIBUTE_SHARD_MYTHOLOGICAL_RESISTANCE;1","ATTRIBUTE_SHARD_TREE_LURKER;1","BRAIDED_GRIFFIN_FEATHER",
        "FATEFUL_STINGER","MYTH_THE_FISH","LOOTING_NEW;7");
    // Saved totals use NEU IDs. Bazaar and sack packets use product IDs instead.
    private static final Map<String,String> PRODUCTS=Map.of(
        "ULTIMATE_CHIMERA;1","ENCHANTMENT_ULTIMATE_CHIMERA_1",
        "LOOTING_NEW;7","ENCHANTMENT_LOOTING_NEW_7",
        "ATTRIBUTE_SHARD_BIG_GAME_HUNTER;1","SHARD_SPHINX",
        "ATTRIBUTE_SHARD_KING_OF_GREED;1","SHARD_KING_MINOS",
        "ATTRIBUTE_SHARD_MYTHOLOGICAL_FORTUNE;1","SHARD_MINOTAUR",
        "ATTRIBUTE_SHARD_MYTHOLOGICAL_RESISTANCE;1","SHARD_CRETAN_BULL",
        "ATTRIBUTE_SHARD_TREE_LURKER;1","SHARD_HARPY");
    static String product(String id) {return PRODUCTS.getOrDefault(id,id);}
    static String drop(String raw) {
        String id=raw.toUpperCase(Locale.ROOT).replace(':',';').replace('-',';');
        if(id.equals("ENCHANTMENT_LOOTING_7")) return "LOOTING_NEW;7";
        if(id.startsWith("SHARD_") || id.startsWith("ENCHANTMENT_"))
            for(var e:PRODUCTS.entrySet()) if(e.getValue().equals(id)) return e.getKey();
        return id;
    }
    static final Pattern SPAWN=Pattern.compile("^(?:Oh|Uh oh|Yikes|Oi|Good Grief|Danger|Woah)! You dug out (?:an? )?([\\w ]+)!$");
    static final Pattern CHAIN=Pattern.compile("^You (?:finished the Griffin burrow chain|dug out a Griffin Burrow)!(?:\\s*\\((\\d+)/(\\d+)\\))?$");
    static final Pattern COINS=Pattern.compile("^Wow! You dug out ([\\d,]+)(?:\\.\\d+)? coins!$");
    private static final Pattern MESSAGE=Pattern.compile("^(Party > )?(?:\\[[^]]+] )*([\\w]{1,16}): (.+)$");
    private static final String NUM="(-?\\d{1,4}(?:\\.\\d+)?)";
    private static final Pattern COORDS=Pattern.compile("(?i)^x: *"+NUM+",? +y: *"+NUM+",? +z: *"+NUM+"(.*)$");
    private static final Pattern INQ=Pattern.compile("(?i)^A MINOS INQUISITOR has spawned near \\[.*] at Coords "+NUM+" "+NUM+" "+NUM+"$");

    /** At most one short hint per confirmed dig, even if several ticks or packets report failure. */
    static final class SpadePrompt {
        private long due,until,cooldown;
        void schedule(long now) {until=0;due=now+1000;}
        void cancel() {due=until=0;}
        void reset() {cancel();cooldown=0;}
        boolean pending(long now) {return due!=0 && now>=due;}
        boolean visible(long now) {return now<until;}
        void tick(long now,boolean allowed) {
            if(!pending(now)) return;
            if(allowed && now>=cooldown && now-due<1000) {
                until=now+1600;
                cooldown=now+4000;
            }
            due=0;
        }
    }

    record Shared(String player,String mob,double x,double y,double z,boolean dead) {}
    static Shared shared(String message,boolean global) {
        var header=MESSAGE.matcher(message);
        if(!header.matches() || header.group(1)==null && !global) return null;
        String player=header.group(2),body=header.group(3);
        if(body.equals("Rare Diana Mob dead!") || body.equals("Inquisitor dead!"))
            return new Shared(player,"",0,0,0,true);
        var match=COORDS.matcher(body);
        String mob=null;
        if(match.matches()) {
            String suffix=match.group(4).toLowerCase(Locale.ROOT);
            for(String name:RARE) if(suffix.contains(name.toLowerCase(Locale.ROOT))) mob=name;
            if(mob==null && suffix.matches(".*\\b(inquisitor|inq)\\b.*")) mob="Minos Inquisitor";
            if(mob==null && suffix.matches(".*\\b(manti|core)\\b.*")) mob="Manticore";
            if(mob==null && suffix.matches(".*\\b(king|minos)\\b.*")) mob="King Minos";
            if(mob==null && header.group(1)!=null && suffix.isBlank()) mob="Rare Mob";
            if(mob==null) return null;
        } else {
            match=INQ.matcher(body);
            if(!match.matches()) return null;
            mob="Minos Inquisitor";
        }
        return new Shared(player,mob,Double.parseDouble(match.group(1)),Double.parseDouble(match.group(2)),Double.parseDouble(match.group(3)),false);
    }
    record Warp(String command,String name,double x,double y,double z,int penalty) {}
    static final List<Warp> WARPS=List.of(
        new Warp("hub","Hub",0.5,77,-0.5,0),
        new Warp("castle","Castle",-250,130,45,10),
        new Warp("crypt","Crypt",-160.5,62,-106.5,15),
        new Warp("da","Dark Auction",91.5,75,173.5,2),
        new Warp("museum","Museum",29,72,1,2),
        new Warp("wizard","Wizard",44.5,119,93.5,0),
        new Warp("stonks","Stonks",-36.5,70,-81.5,5),
        new Warp("taylor","Taylor",29.5,73,-41.5,2));
    static Warp nearest(double x,double y,double z,double distance,int required,Predicate<String> ignored) {
        Warp best=null;
        double limit=distance-required;
        for(var w:WARPS) {
            if(ignored.test(w.command)) continue;
            double dx=x-w.x,dy=y-w.y,dz=z-w.z;
            double cost=Math.sqrt(dx*dx+dy*dy+dz*dz)+w.penalty;
            if(cost<limit) {best=w;limit=cost;}
        }
        return best;
    }
    private DianaRules() {}
}
