package dev.uns.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypeItemStackKt;
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;
import tech.thatgravyboat.skyblockapi.utils.extentions.ItemStackExtensionsKt;

/** Condenses a drill's installed parts into a short, readable tooltip section. */
final class DrillLoreCleanup {
    private DrillLoreCleanup() {}

    static void modify(ItemStack stack,List<Component> lines) {
        if(!UnsClient.STATS.flag("drillLoreCleanup",false)
            || !SkyblockContext.onSkyblock(Minecraft.getInstance())) return;

        String id=ItemStackExtensionsKt.getSkyBlockId(stack);
        if(id==null || !id.toUpperCase(java.util.Locale.ROOT).contains("DRILL")) return;

        int start=-1;
        for(int i=0;i<lines.size();i++) {
            String text=lines.get(i).getString().replaceAll("§.","").toLowerCase(java.util.Locale.ROOT);
            if(text.contains("fuel tank:") || text.contains("drill engine:") || text.contains("upgrade module:")) {
                start=i;
                break;
            }
        }
        if(start<0) return;

        int end=start;
        while(end<lines.size() && !lines.get(end).getString().isBlank()) end++;
        int tail=end;
        while(tail<lines.size() && lines.get(tail).getString().isBlank()) tail++;

        List<Component> cleaned=new ArrayList<>(lines.size()+1);
        cleaned.addAll(lines.subList(0,start));
        addPart(cleaned,"Fuel Tank",DataTypeItemStackKt.getData(stack,DataTypes.INSTANCE.getFUEL_TANK()));
        addPart(cleaned,"Drill Engine",DataTypeItemStackKt.getData(stack,DataTypes.INSTANCE.getENGINE()));
        addPart(cleaned,"Upgrade Module",DataTypeItemStackKt.getData(stack,DataTypes.INSTANCE.getUPGRADE_MODULE()));
        if(tail> end || tail<lines.size()) cleaned.add(CommonComponents.EMPTY);
        if(tail<lines.size()) cleaned.addAll(lines.subList(tail,lines.size()));
        lines.clear();
        lines.addAll(cleaned);
    }

    private static void addPart(List<Component> lines,String label,String id) {
        Component value;
        if(id==null || id.isBlank()) {
            value=Component.literal("Not Installed").withStyle(ChatFormatting.RED);
        } else {
            value=SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id).getHoverName();
        }
        lines.add(Component.literal(label+": ").withStyle(ChatFormatting.GRAY).append(value));
    }
}
