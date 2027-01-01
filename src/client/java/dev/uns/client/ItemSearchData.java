package dev.uns.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.profile.items.storage.StorageAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.loadout.ArmorWardrobeAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.loadout.EquipmentWardrobeAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.equipment.EquipmentAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.vault.VaultAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.museum.MuseumAPI;
import tech.thatgravyboat.skyblockapi.api.profile.maxwell.MaxwellAPI;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeSlot;
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId;

/** Current profile's locally known item locations. */
final class ItemSearchData {
    enum Source {
        INVENTORY("Inventory"),SACKS("Sacks"),BACKPACKS("Backpacks"),ENDERCHEST("Ender Chest"),
        WARDROBE("Wardrobe"),ACCESSORIES("Accessory Bag"),VAULT("Vault"),MUSEUM("Museum"),FORGE("Forge"),
        RIFT("Rift Storage"),CHESTS("Island Chests");
        final String label;
        Source(String label) {this.label=label;}
        boolean enabled() {return UnsClient.STATS.flag("itemSearch."+name(),true);}
    }
    record Entry(ItemStack stack,String name,long count,Source source,String location,String command) {}
    static List<Entry> collect(Minecraft client) {return collect(client,false);}
    static List<Entry> collect(Minecraft client,boolean includeAll) {
        List<Entry> entries=new ArrayList<>();
        if(client.player==null || !SkyblockContext.onSkyblock(client)) return entries;
        if(includeAll || Source.INVENTORY.enabled()) {
            var inventory=client.player.getInventory();
            for(int i=0;i<inventory.getContainerSize();i++) add(entries,inventory.getItem(i),Source.INVENTORY,"Inventory",null);
            for(var stack:EquipmentAPI.INSTANCE.getIslandEquipment().values()) add(entries,stack,Source.INVENTORY,"Equipment",null);
        }
        if(includeAll || Source.SACKS.enabled()) {
            SacksAPI.INSTANCE.getSackItems().forEach((id,count)->{
                if(count==null || count<=0) return;
                ItemStack stack=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
                String name;
                if(stack.isEmpty()) {
                    stack=new ItemStack(net.minecraft.world.item.Items.PAPER);
                    name=id.replace('_',' ');
                    stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal(name));
                } else name=clean(stack);
                String sack=SackValues.sackForItem(id);
                entries.add(new Entry(stack.copy(),name,count,Source.SACKS,"Sacks",sack.isBlank()?"sacks":"sack:"+sack));
            });
        }
        if(includeAll || Source.BACKPACKS.enabled()) for(var page:StorageAPI.INSTANCE.getBackpacks()) {
            int number=page.getIndex()+1;
            String location=StorageRenamer.location(StorageNameRules.Kind.BACKPACK,number);
            for(var stack:page.getItems()) add(entries,stack,Source.BACKPACKS,location,"bp "+number);
        }
        if(includeAll || Source.ENDERCHEST.enabled()) for(var page:StorageAPI.INSTANCE.getEnderchests()) {
            int number=page.getIndex()+1;
            String location=StorageRenamer.location(StorageNameRules.Kind.ENDER_CHEST,number);
            for(var stack:page.getItems()) add(entries,stack,Source.ENDERCHEST,location,"ec "+number);
        }
        if(includeAll || Source.RIFT.enabled()) for(var page:StorageAPI.INSTANCE.getRiftStorage()) {
            int number=page.getIndex()+1;
            boolean inRift=tech.thatgravyboat.skyblockapi.api.location.LocationAPI.INSTANCE.getIsland()
                ==tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland.THE_RIFT;
            String location=StorageRenamer.location(StorageNameRules.Kind.RIFT_CHEST,number);
            for(var stack:page.getItems()) add(entries,stack,Source.RIFT,location,inRift?"ec "+number:null);
        }
        if(includeAll || Source.WARDROBE.enabled()) {
            var armor=ArmorWardrobeAPI.INSTANCE;
            for(var slot:armor.getSlots()) {
                if(Objects.equals(slot.getId(),armor.getCurrentSlot())) continue;
                int id=slot.getId();
                for(var stack:slot.getSlots()) add(entries,stack,Source.WARDROBE,"Armor set "+id,"wd "+((id-1)/9+1));
            }
            var equipment=EquipmentWardrobeAPI.INSTANCE;
            for(var slot:equipment.getSlots()) {
                if(Objects.equals(slot.getId(),equipment.getCurrentSlot())) continue;
                int id=slot.getId();
                for(var stack:slot.getSlots()) add(entries,stack,Source.WARDROBE,"Equipment set "+id,"eq "+((id-1)/9+1));
            }
        }
        if(includeAll || Source.ACCESSORIES.enabled()) for(var stack:MaxwellAPI.INSTANCE.getAccessories()) add(entries,stack,Source.ACCESSORIES,"Accessory Bag","accessorybag");
        if(includeAll || Source.VAULT.enabled()) for(var stack:VaultAPI.INSTANCE.getItems()) add(entries,stack,Source.VAULT,"Vault","bank");
        if(includeAll || Source.MUSEUM.enabled()) for(var stack:MuseumAPI.INSTANCE.getAllItems()) add(entries,stack,Source.MUSEUM,"Museum",null);
        if(includeAll || Source.FORGE.enabled()) {
            // Kotlin value-class accessors have mangled JVM names in the bundled API.
            for(var slot:ForgeAPI.INSTANCE.getForgeSlots().entrySet()) {
                try {
                    String wrapped=(String)ForgeSlot.class.getMethod("getSkyBlockId-EnzYQXU").invoke(slot.getValue());
                    if(wrapped==null) continue;
                    String id=(String)SkyBlockId.class.getMethod("getSkyblockId-impl",String.class).invoke(null,wrapped);
                    ItemStack stack=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
                    add(entries,stack,Source.FORGE,"Forge slot "+slot.getKey(),null);
                } catch(ReflectiveOperationException ignored) {
                    // An unsupported API version simply has no Forge results.
                    break;
                }
            }
        }
        if(includeAll || Source.CHESTS.enabled()) ItemSearchChests.append(entries);
        List<Entry> merged=mergeStacks(entries);
        merged.sort(Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Entry::location,String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(merged);
    }
    private record Bucket(Source source,String location,int itemHash) {}
    private static List<Entry> mergeStacks(List<Entry> entries) {
        Map<Bucket,List<Integer>> buckets=new HashMap<>();
        List<Entry> merged=new ArrayList<>();
        for(Entry entry:entries) {
            var key=new Bucket(entry.source,entry.location,ItemStack.hashItemAndComponents(entry.stack));
            var indexes=buckets.computeIfAbsent(key,k->new ArrayList<>());
            boolean found=false;
            for(int index:indexes) {
                var old=merged.get(index);
                if(old.name.equals(entry.name) && ItemStack.isSameItemSameComponents(old.stack,entry.stack)) {
                    merged.set(index,new Entry(old.stack,old.name,old.count+entry.count,old.source,old.location,old.command));
                    found=true;
                    break;
                }
            }
            if(!found) {indexes.add(merged.size());merged.add(entry);}
        }
        return merged;
    }
    private static String clean(ItemStack stack) {return stack.getHoverName().getString().replaceAll("§.","").strip();}
    static void add(List<Entry> entries,ItemStack stack,Source source,String location,String command) {
        if(stack==null || stack.isEmpty() || stack.getCount()<=0) return;
        entries.add(new Entry(stack.copy(),clean(stack),stack.getCount(),source,location,command));
    }
    private ItemSearchData() {}
}
