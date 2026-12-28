package dev.uns.client.kuudra;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.uns.client.KuudraTools;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import static dev.uns.client.kuudra.KuudraCompat.mc;
import dev.uns.client.kuudra.KuudraCompat.Symbols;

/** Native 26.3 equivalents of the NoFrills utility methods used by Kuudra. */
public final class Utils {
    public static boolean isInKuudra() {return KuudraTools.inKuudra();}
    public static boolean isInLootArea() {return KuudraTools.inLootArea();}
    public static boolean isInZone(int x1,int y1,int z1,int x2,int y2,int z2) {
        if(mc.player==null) return false;var p=mc.player.position();
        return p.x>=Math.min(x1,x2) && p.x<=Math.max(x1,x2) && p.y>=Math.min(y1,y2) && p.y<=Math.max(y1,y2) && p.z>=Math.min(z1,z2) && p.z<=Math.max(z1,z2);
    }
    public static String toPlain(Component c) {return c.getString().replaceAll("§.","");}
    public static String toLower(String s) {return s.toLowerCase(Locale.ROOT);}
    public static String toUpper(String s) {return s.toUpperCase(Locale.ROOT);}
    public static String toID(String s) {return toUpper(s.replace(' ','_'));}
    public static List<Entity> getEntities() {return KuudraRuntime.entities();}
    public static AABB getLerpedBox(Entity e,float delta) {return e.getBoundingBox().move(e.getPosition(delta).subtract(e.position()));}
    public static List<Component> getLoreText(ItemStack item) {var lore=item.get(DataComponents.LORE);return lore==null?List.of():lore.lines();}
    public static List<String> getLoreLines(ItemStack item) {return getLoreText(item).stream().map(Utils::toPlain).map(String::strip).toList();}
    public static CompoundTag getCustomData(ItemStack item) {var data=item.get(DataComponents.CUSTOM_DATA);return data==null?null:data.copyTag();}
    public static String getSkyblockId(ItemStack item) {var data=getCustomData(item);return data==null?"":getSkyblockId(data);}
    public static String getSkyblockId(CompoundTag data) {return data.getStringOr("id","");}
    public static boolean hasTexturePayload(ItemStack item,int hash) {var profile=item.get(DataComponents.PROFILE);return profile!=null && profile.partialProfile().properties().get("textures").stream().anyMatch(p->p.value().hashCode()==hash);}
    public static BlockPos findGround(BlockPos pos,int distance) {for(int i=0;i<=Math.clamp(distance,0,256);i++) if(!mc.level.getBlockState(pos.below(i)).isAir()) return pos.below(i);return pos;}
    public static Optional<Integer> parseInt(String s) {try{return Optional.of(Integer.parseInt(s));}catch(NumberFormatException e){return Optional.empty();}}
    public static int parseRoman(String roman) {int total=0,last=0;for(int i=roman.length()-1;i>=0;i--){int n=switch(roman.charAt(i)){case 'I'->1;case 'V'->5;case 'X'->10;case 'L'->50;case 'C'->100;default->0;};total+=n<last?-n:n;last=n;}return total;}
    public static Pattern pattern(String s) {return Pattern.compile(s);}
    public static boolean hasItemQuantity(String s) {return s.matches(".* x[0-9,]+");}
    public static boolean isPaginatedMenu(String title,String name) {return title.matches("(?:\\([0-9]+/[0-9]+\\) )?"+Pattern.quote(name));}
    public static Optional<Style> getStyle(Component text,Predicate<String> match) {return text.visit((style,s)->match.test(s)?Optional.of(style):Optional.empty(),Style.EMPTY);}
    public static boolean hasColor(Style s,ChatFormatting c) {return s.getColor()!=null && Objects.equals(s.getColor(),Style.EMPTY.withColor(c).getColor());}
    public static String format(String template,Object... args) {for(Object value:args) template=template.replaceFirst("\\{\\}",java.util.regex.Matcher.quoteReplacement(String.valueOf(value)));return template;}
    public static String formatSeparator(double n) {return String.format(Locale.US,"%,.0f",n);}
    public static MutableComponent getShortTag() {return Component.empty().append(Component.literal("[UNS] ").withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.BOLD));}
    public static void infoFormat(String s,Object... args) {if(mc.player!=null) mc.player.sendSystemMessage(getShortTag().append(Component.literal(format(s,args)).withStyle(ChatFormatting.WHITE)));}
    public static void sendMessage(String s) {if(mc.getConnection()!=null && isInKuudra()) {if(s.startsWith("/")) mc.getConnection().sendCommand(s.substring(1));else mc.getConnection().sendChat(s);}}
    public static void playSound(Holder<SoundEvent> sound,float volume,float pitch) {mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound.value(),pitch,volume));}
    // Imported market-ID normalizers are appended by scripts/import-nofrills-kuudra.ps1.

    public static String getMarketId(Component text) {
        String name = toPlain(text);
        if (hasItemQuantity(name)) {
            name = name.substring(0, name.lastIndexOf(" ")).trim();
        }
        if (name.startsWith("Enchanted Book (") && name.endsWith(")")) {
            String enchant = name.substring(name.indexOf("(") + 1, name.indexOf(")"))
                    .replace("Hardened Vitality", "Hardened Mana")
                    .replace("Strong Vitality", "Strong Mana")
                    .replace("Vampiric Vitality", "Mana Vampire")
                    .replace("Vivacious Vitality", "Ferocious Mana");
            String enchantName = toID(enchant.substring(0, enchant.lastIndexOf(" ")));
            int enchantLevel = parseRoman(enchant.substring(enchant.lastIndexOf(" ") + 1));
            Optional<Style> style = getStyle(text, enchant::equals);
            if (style.isPresent() && hasColor(style.get(), ChatFormatting.LIGHT_PURPLE) && !enchantName.startsWith("ULTIMATE_")) {
                return format("ENCHANTMENT_ULTIMATE_{}_{}", enchantName, enchantLevel);
            }
            return format("ENCHANTMENT_{}_{}", enchantName, enchantLevel);
        }
        if (name.endsWith(" Essence")) {
            return format("ESSENCE_{}", toID(name.substring(0, name.lastIndexOf(" "))));
        }
        if (name.endsWith(" Dye")) {
            return format("DYE_{}", toID(name.substring(0, name.lastIndexOf(" "))));
        }
        if (name.startsWith("Master Skull - Tier ")) {
            return toID(name.replace(" - ", " "));
        }
        if (name.startsWith("[Lvl 1] ")) {
            String petName = name.substring(name.indexOf("]") + 2);
            Optional<Style> styleOptional = getStyle(text, petName::equals);
            String rarity = "COMMON";
            if (styleOptional.isPresent()) {
                Style style = styleOptional.get();
                if (hasColor(style, ChatFormatting.GOLD)) rarity = "LEGENDARY";
                if (hasColor(style, ChatFormatting.DARK_PURPLE)) rarity = "EPIC";
                if (hasColor(style, ChatFormatting.BLUE)) rarity = "RARE";
                if (hasColor(style, ChatFormatting.GREEN)) rarity = "UNCOMMON";
            }
            return format("{}_PET_{}", toID(petName), rarity);
        }
        if (name.endsWith(" Shard")) {
            return ShardData.getId(name);
        }
        return switch (name) {
            case "Shadow Warp" -> "SHADOW_WARP_SCROLL";
            case "Wither Shield" -> "WITHER_SHIELD_SCROLL";
            case "Implosion" -> "IMPLOSION_SCROLL";
            case "Giant's Sword" -> "GIANTS_SWORD";
            case "Warped Stone" -> "AOTE_STONE";
            case "Spirit Boots" -> "THORNS_BOOTS";
            case "Spirit Shortbow" -> "ITEM_SPIRIT_BOW";
            case "Spirit Stone" -> "SPIRIT_DECOY";
            case "Adaptive Blade" -> "STONE_BLADE";
            case "Wither Cloak Sword" -> "WITHER_CLOAK";
            case "Dungeon Disc" -> "DUNGEON_DISC_1";
            case "Clown Disc" -> "DUNGEON_DISC_2";
            case "Watcher Disc" -> "DUNGEON_DISC_3";
            case "Old Disc" -> "DUNGEON_DISC_4";
            case "Necron Disc" -> "DUNGEON_DISC_5";
            case "Shiny Wither Helmet" -> "WITHER_HELMET";
            case "Shiny Wither Chestplate" -> "WITHER_CHESTPLATE";
            case "Shiny Wither Leggings" -> "WITHER_LEGGINGS";
            case "Shiny Wither Boots" -> "WITHER_BOOTS";
            case "Shiny Necron's Handle" -> "NECRON_HANDLE";
            case "Dusty Travel Scroll to the Kuudra Skull" -> "NETHER_FORTRESS_BOSS_TRAVEL_SCROLL";
            case "Hellstorm Wand" -> "HELLSTORM_STAFF";
            default -> toID(name.replace(Symbols.DUNGEON_STAR.toString(), "").trim());
        };
    }

    public static String getMarketId(ItemStack stack) {
        String shardId = ShardData.getId(stack);
        if (!shardId.isEmpty()) {
            return shardId;
        }
        CompoundTag data = getCustomData(stack);
        if (data == null) {
            return "";
        }
        String id = getSkyblockId(data);
        if (data.getIntOr("baseStatBoostPercentage", 0) == 50) {
            return format("{}_MAX_BOOST_TIER_{}", id, data.getIntOr("item_tier", 0));
        }
        switch (id) {
            case "PET" -> {
                String petInfo = data.getString("petInfo").orElse("");
                if (!petInfo.isEmpty()) {
                    JsonObject petData = JsonParser.parseString(petInfo).getAsJsonObject();
                    return format("{}_PET_{}", petData.get("type").getAsString(), petData.get("tier").getAsString());
                }
                return "UNKNOWN_PET";
            }
            case "RUNE", "UNIQUE_RUNE" -> {
                CompoundTag runeData = data.getCompound("runes").orElse(null);
                if (runeData != null && !runeData.keySet().isEmpty()) {
                    String runeId = (String) runeData.keySet().toArray()[0];
                    return format("{}_{}_RUNE", runeId, runeData.getInt(runeId).orElse(0));
                }
                return "EMPTY_RUNE";
            }
            case "ENCHANTED_BOOK" -> {
                CompoundTag enchantData = data.getCompound("enchantments").orElse(null);
                if (enchantData != null && enchantData.keySet().size() == 1) {
                    String enchantId = (String) enchantData.keySet().toArray()[0];
                    int enchantLevel = enchantData.getInt(enchantId).orElse(0);
                    return format("ENCHANTMENT_{}_{}", toUpper(enchantId), enchantLevel);
                }
                return "ENCHANTMENT_UNKNOWN";
            }
            case "POTION" -> {
                String potion = data.getString("potion").orElse("");
                if (!potion.isEmpty()) {
                    return format("{}_{}_POTION",
                            toUpper(potion),
                            data.getInt("potion_level").orElse(0)
                    );
                }
                return "UNKNOWN_POTION";
            }
        }
        return id;
    }
}
