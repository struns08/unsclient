package dev.uns.client;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import tech.thatgravyboat.skyblockapi.api.profile.PetsAPI;
import tech.thatgravyboat.skyblockapi.api.profile.items.equipment.EquipmentAPI;
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

final class EquipmentReminders {
    static final int MODULE=93;
    static final String[] ACTIVITIES={"Mining","Foraging","Fishing","Farming","Combat","Dungeons"};
    private static Object world;
    private static String activity="",warned="";
    private static long entered;
    private static int ticks;
    static boolean enabled() {return UnsClient.STATS.flag("equipmentReminders",false);}
    static String key(String activity) {return "equipmentPreset."+activity+".";}
    static void init() {ClientTickEvents.END_CLIENT_TICK.register(EquipmentReminders::tick);}
    private static Set<String> armor(Minecraft mc) {
        Set<String> ids=new LinkedHashSet<>();if(mc.player==null) return ids;
        for(var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
            ItemStack stack=mc.player.getItemBySlot(slot);if(stack.isEmpty()) continue;
            String id=EquipmentPresetRules.normalize(ItemStackExtensionsKt.getApiId(stack));if(!id.isEmpty()) ids.add(id);
        }
        return ids;
    }
    private static Set<String> equipment() {
        Set<String> ids=new LinkedHashSet<>();for(ItemStack stack:EquipmentAPI.INSTANCE.getIslandEquipment().values()) {
            if(stack.isEmpty()) continue;
            String id=EquipmentPresetRules.normalize(ItemStackExtensionsKt.getApiId(stack));if(!id.isEmpty()) ids.add(id);
        }return ids;
    }
    static void capture(String target) {
        var mc=Minecraft.getInstance();if(mc.player==null) return;
        String key=key(target);
        UnsClient.STATS.setTextOption(key+"pet",Optional.ofNullable(PetsAPI.INSTANCE.getPet()).orElse(""));
        UnsClient.STATS.setTextOption(key+"armor",String.join(", ",armor(mc)));
        Set<String> gear=equipment();
        if(!gear.isEmpty()) UnsClient.STATS.setTextOption(key+"equipment",String.join(", ",gear));
        UnsClient.STATS.setFlag(key+"enabled",true);warned="";
        UnsClient.STATS.save();
    }
    static void clear(String target) {
        String key=key(target);for(String part:List.of("pet","armor","equipment")) UnsClient.STATS.setTextOption(key+part,"");
        UnsClient.STATS.setFlag(key+"enabled",false);warned="";
    }
    private static String activity(Minecraft mc) {
        var island=LocationAPI.INSTANCE.getIsland();if(island==null) return "";
        ItemStack held=mc.player.getMainHandItem();
        String id=Optional.ofNullable(ItemStackExtensionsKt.getApiId(held)).orElse("");
        String tool=held.is(net.minecraft.world.item.Items.FISHING_ROD)?"Fishing":held.is(ItemTags.AXES)?"Foraging":held.is(ItemTags.HOES)?"Farming"
            :held.is(ItemTags.PICKAXES) || id.contains("DRILL") || id.equals("GEMSTONE_GAUNTLET")?"Mining":held.is(ItemTags.SWORDS) || held.is(net.minecraft.world.item.Items.BOW) || held.is(net.minecraft.world.item.Items.CROSSBOW)?"Combat":"";
        return EquipmentPresetRules.activity(island.name(),tool);
    }
    private static void tick(Minecraft mc) {
        if(!enabled() || mc.player==null || mc.level==null || !SkyblockContext.onSkyblock(mc)) {activity="";warned="";world=null;return;}
        if(ticks++%20!=0) return;
        String next=activity(mc);long now=System.nanoTime()/1000000;
        if(world!=mc.level || !next.equals(activity)) {world=mc.level;activity=next;entered=now;warned="";}
        if(activity.isEmpty() || now-entered<4000 || mc.gui.screen()!=null || !UnsClient.STATS.flag(key(activity)+"enabled",false)) return;
        String key=key(activity),expectedPet=UnsClient.STATS.textOption(key+"pet","");
        List<String> problems=new ArrayList<>();
        String actualPet=PetsAPI.INSTANCE.getPet();
        if(!expectedPet.isBlank() && !EquipmentPresetRules.normalize(expectedPet).equals(EquipmentPresetRules.normalize(actualPet)))
            problems.add(actualPet==null || actualPet.isBlank()?"Pet data unavailable; open Pets to sync":"Pet: "+expectedPet.replace('_',' '));
        var missingArmor=EquipmentPresetRules.missing(UnsClient.STATS.textOption(key+"armor",""),armor(mc));
        if(!missingArmor.isEmpty()) problems.add("Armor: "+String.join(", ",missingArmor).replace('_',' '));
        String expectedEquipment=UnsClient.STATS.textOption(key+"equipment","");
        Set<String> gear=equipment();var missingGear=EquipmentPresetRules.missing(expectedEquipment,gear);
        if(!missingGear.isEmpty()) problems.add(gear.isEmpty()?"Open Equipment to sync your worn equipment":"Equipment: "+String.join(", ",missingGear).replace('_',' '));
        if(problems.isEmpty()) {warned="";return;}
        String signature=activity+"|"+String.join("|",problems);
        if(signature.equals(warned)) return;
        // One reminder per activity visit; changes while syncing do not spam it.
        if(!warned.isEmpty()) return;
        warned=signature;
        Component text=Component.literal(activity+" preset: "+String.join(" · ",problems)).withStyle(ChatFormatting.YELLOW).withStyle(style->style.withBold(false));
        if(UnsClient.STATS.flag("equipmentReminderChat",true)) mc.player.sendSystemMessage(ChatMessages.prefix().append(text));
        if(UnsClient.STATS.flag("equipmentReminderCard",true)) NotificationHud.show(text,ItemStack.EMPTY,5000);
    }
    private EquipmentReminders() {}
}
