package dev.uns.client;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI;
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData;
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.Pricing;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Joins profile counts to the sacks actually visible in the server menu. */
final class SackValues {
    record Target(int slot, String id, String name) {}
    record Row(String name, String detail, int count, long value, ItemStack icon, Target target) {}
    record View(List<Row> sacks, List<Row> items, long total) {}
    private static final Pattern STORED=Pattern.compile("(?i)^Stored:\\s*([\\d,]+)\\s*/.*");
    private static final Pattern SIZE=Pattern.compile("(^|_)(?:SMALL|MEDIUM|LARGE)_");
    private static final Map<String,Set<String>> CONTENTS=new LinkedHashMap<>();
    private static final Map<String,Integer> observed=new HashMap<>();
    private static final Map<String,Boolean> searchCache=new HashMap<>();
    private static String cachedQuery="";
    private static UUID profile;
    private static java.lang.ref.WeakReference<Object> world=new java.lang.ref.WeakReference<>(null);
    private static final Comparator<Row> BY_VALUE=Comparator.comparingLong(Row::value).reversed().thenComparing(Row::name);
    static {
        Properties index=new Properties();
        try(var in=SackValues.class.getResourceAsStream("/assets/uns/sacks.properties")) {
            if(in!=null) index.load(in);
        } catch(IOException ex) {
            org.slf4j.LoggerFactory.getLogger("Uns").warn("Could not load the sack index",ex);
        }
        for(String sack:index.stringPropertyNames()) {
            Set<String> ids=new LinkedHashSet<>();
            for(String id:index.getProperty(sack).split(" ")) if(!id.isEmpty()) ids.add(id);
            CONTENTS.put(sack,ids);
        }
    }

    static String clean(String text) {
        return text.replaceAll("§.","").strip();
    }

    private static String key(String id) {
        String key=SIZE.matcher(id.toUpperCase(Locale.ROOT).replace(' ','_')).replaceFirst("$1");
        return switch(key) {
            case "GEMSTONES_SACK" -> "GEMSTONE_SACK";
            case "RUNES_SACK" -> "RUNE_SACK";
            default -> key;
        };
    }

    static boolean sameSack(String first,String second) {
        return !first.isBlank()&&!second.isBlank()&&key(first).equals(key(second));
    }

    static String sackForItem(String itemId) {
        String item=itemKey(itemId);
        for(var owned:SacksAPI.INSTANCE.getOwnedSackIds()) {
            String sack=key(owned.getId());
            if(CONTENTS.getOrDefault(sack,Set.of()).contains(item)) return sack;
        }
        for(var entry:CONTENTS.entrySet()) if(entry.getValue().contains(item)) return entry.getKey();
        return "";
    }

    /** All items accepted by the bundled sack catalogue, including items learned from opened sacks. */
    static List<String> grindableItemIds() {
        Set<String> ids=new LinkedHashSet<>();
        for(Set<String> contents:CONTENTS.values()) ids.addAll(contents);
        return ids.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    static String id(ItemStack stack) {
        if(stack.isEmpty()) return "";
        String id=ItemStackExtensionsKt.getSkyBlockId(stack);
        if(id==null || id.isBlank()) {
            String label=clean(stack.getHoverName().getString());
            id=SkyBlockItemsRepo.INSTANCE.getIdByName(label);
            if((id==null || id.isBlank()) && CONTENTS.containsKey(key(label))) return key(label);
        }
        return id==null?"":id;
    }

    private static String itemKey(String id) {
        // NEU metadata variants use a dash. Hypixel uses a colon.
        return id.replace('-',':');
    }

    static boolean sackMatches(ItemStack stack,String query) {
        if(query.isBlank()) return false;
        String term=query.strip().toLowerCase(Locale.ROOT);
        if(!term.equals(cachedQuery)) {searchCache.clear();cachedQuery=term;}
        String sack=key(id(stack));
        if(!CONTENTS.containsKey(sack)) return false;
        return searchCache.computeIfAbsent(sack,k->{
            for(String member:CONTENTS.getOrDefault(k,Set.of())) {
                String item=itemKey(member);
                if(item.replace('_',' ').toLowerCase(Locale.ROOT).contains(term)) return true;
                ItemStack icon=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(item);
                if(!icon.isEmpty() && clean(icon.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(term))
                    return true;
            }
            return false;
        });
    }

    static boolean itemMatches(ItemStack stack,String query) {
        if(query.isBlank() || stack.isEmpty()) return false;
        String term=query.strip().toLowerCase(Locale.ROOT);
        String label=clean(stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
        if(label.contains(term)) return true;
        String raw=id(stack);
        return !raw.isBlank() && raw.replace('_',' ').toLowerCase(Locale.ROOT).contains(term);
    }

    static boolean sackItem(ItemStack stack) {
        var lore=stack.get(DataComponents.LORE);
        if(lore==null) return false;
        for(var line:lore.lines()) if(STORED.matcher(clean(line.getString())).matches()) return true;
        return false;
    }

    @SuppressWarnings("deprecation")
    static View read(AbstractContainerScreen<?> screen,boolean overview) {
        Map<String,Integer> counts=new LinkedHashMap<>();
        // The string-keyed API resolves SkyBlockId wrappers and item overrides.
        SacksAPI.INSTANCE.getSackItems().forEach((id,n)->counts.put(itemKey(id),n));
        // Keep a local fallback for slots the API hasn't indexed yet, scoped to this world and profile.
        var currentWorld=Minecraft.getInstance().level;
        UUID currentProfile=ProfileAPI.INSTANCE.getProfileUuid();
        if(world.get()!=currentWorld || !Objects.equals(currentProfile,profile)) {
            observed.clear();
            world=new java.lang.ref.WeakReference<>(currentWorld);
            profile=currentProfile;
        }
        observed.keySet().removeAll(counts.keySet());
        counts.putAll(observed);
        var slots=screen.getMenu().slots;
        int count=Math.max(0,slots.size()-36);
        Map<String,Target> targets=new LinkedHashMap<>();
        Map<String,ItemStack> icons=new HashMap<>();
        Map<String,String> names=new HashMap<>();
        Map<String,Target> sources=new HashMap<>();
        Map<String,Set<String>> members=new LinkedHashMap<>();
        String title=clean(screen.getTitle().getString());
        String openSack=key(title);
        Set<String> visible=new LinkedHashSet<>();
        for(int i=0;i<count;i++) {
            ItemStack stack=slots.get(i).getItem();
            if(stack.isEmpty() || !stack.has(DataComponents.CUSTOM_NAME) && !stack.has(DataComponents.LORE)) continue;
            String label=clean(stack.getHoverName().getString());
            if(label.isBlank()) continue;
            String raw=id(stack);
            if(overview) {
                if(!raw.endsWith("_SACK") || raw.equals("SACK_OF_SACKS")) continue;
                String sack=key(raw);
                if(targets.containsKey(sack)) continue;
                Target target=new Target(i,raw,label.replaceFirst("(?i)^(Small|Medium|Large) ",""));
                targets.put(sack,target);
                Set<String> ids=new LinkedHashSet<>();
                for(String member:CONTENTS.getOrDefault(sack,Set.of())) {
                    String item=itemKey(member);
                    ids.add(item);
                    sources.putIfAbsent(item,target);
                }
                members.put(sack,ids);
                continue;
            }
            var lore=stack.get(DataComponents.LORE);
            if(lore==null) continue;
            int stored=-1;
            for(var line:lore.lines()) {
                var match=STORED.matcher(clean(line.getString()));
                if(match.matches()) {
                    try { stored=Integer.parseInt(match.group(1).replace(",","")); }
                    catch(NumberFormatException ignored) {}
                    break;
                }
            }
            if(stored>=0) {
                String resolved=SkyBlockItemsRepo.INSTANCE.getIdByName(label);
                if(resolved!=null && !resolved.isEmpty()) raw=resolved;
            }
            if(raw.isBlank()) continue;
            String item=itemKey(raw);
            if(stored>=0) {
                counts.put(item,stored);
                observed.put(item,stored);
                // Remember new server items even before the bundled sack index is updated.
                CONTENTS.computeIfAbsent(openSack,k->new LinkedHashSet<>()).add(item);
                searchCache.clear();
            }
            if(stored>=0 || counts.containsKey(item)) {
                visible.add(item);
                names.put(item,label);
                icons.put(item,stack);
            }
        }
        // Gemstone slots combine several tiers. The profile stores each tier separately.
        if(openSack.equals("GEMSTONE_SACK"))
            visible.addAll(CONTENTS.getOrDefault("GEMSTONE_SACK",Set.of()));
        boolean bazaar=UnsClient.STATS.flag("sackValueBazaar",false);
        boolean hideZero=UnsClient.STATS.flag("sackValueHideZero",true);
        Map<String,Row> items=new LinkedHashMap<>();
        long total=0;
        for(var entry:counts.entrySet()) {
            String item=entry.getKey();
            int amount=entry.getValue();
            if(amount<=0 || !overview && !visible.contains(item)) continue;
            long value=price(item,amount,bazaar);
            if(hideZero && value<=0) continue;
            ItemStack icon=icons.get(item);
            if(icon==null) icon=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(item);
            String name=names.getOrDefault(item,clean(icon.getHoverName().getString()));
            if(icon.isEmpty() || name.isBlank()) name=item.replace('_',' ');
            Target target=sources.get(item);
            items.put(item,new Row(name,target==null?"":target.name,amount,value,icon,target));
            total+=value;
        }

        List<Row> sacks=new ArrayList<>();
        for(var entry:targets.entrySet()) {
            Target target=entry.getValue();
            long subtotal=0;
            Row best=null;
            boolean known=false;
            for(String member:members.get(entry.getKey())) {
                known|=counts.containsKey(member);
                Row row=items.get(member);
                if(row==null) continue;
                subtotal+=row.value;
                if(best==null || row.value>best.value) best=row;
            }
            String detail=best!=null?best.name:known?"No valued items":"Open to sync";
            sacks.add(new Row(target.name,detail,0,known?subtotal:-1,slots.get(target.slot).getItem().copy(),target));
        }
        // Each distinct item contributes once to the total even when two sacks accept it.
        sacks.sort(BY_VALUE);
        return new View(sacks,items.values().stream().sorted(BY_VALUE).toList(),overview && counts.isEmpty()?-1:total);
    }

    private static long price(String id,int amount,boolean bazaar) {
        if(bazaar) return Math.max(0L,Pricing.INSTANCE.getPrice(id))*amount;
        Float unit=ItemData.INSTANCE.getNpcSellPrice(id);
        return unit==null?0:Math.max(0,Math.round(unit.doubleValue()*amount));
    }
    private SackValues() {}
}
