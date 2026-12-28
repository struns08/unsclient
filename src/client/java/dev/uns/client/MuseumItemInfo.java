package dev.uns.client;

import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.ChatFormatting;
import tech.thatgravyboat.skyblockapi.api.data.stored.MuseumStorage;
import tech.thatgravyboat.skyblockapi.api.profile.items.museum.MuseumAPI;
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId;

/** Kotlin value-class methods need their JVM names when called from Java. */
final class MuseumItemInfo {
    enum Status {
        DONATED("Donated",ChatFormatting.GREEN),
        NOT_DONATED("Not donated",ChatFormatting.RED),
        UNSYNCED("Unknown - open Museum to sync",ChatFormatting.GRAY);
        final String label;
        final ChatFormatting color;
        Status(String label,ChatFormatting color) {this.label=label;this.color=color;}
    }
    private static final Method ELIGIBLE=find("isMuseumItem");
    private static final Method DONATED=find("isDonated");
    private static final Method ITEM_ID=Arrays.stream(SkyBlockId.Companion.getClass().getMethods())
        .filter(method->method.getName().startsWith("item-") && method.getParameterCount()==1
            && method.getParameterTypes()[0]==String.class && method.getReturnType()==String.class)
        .findFirst().orElse(null);
    private static Method find(String name) {
        return Arrays.stream(MuseumAPI.class.getMethods())
            .filter(method->method.getName().startsWith(name+"-") && method.getParameterCount()==1
                && method.getParameterTypes()[0]==String.class && method.getReturnType()==boolean.class)
            .findFirst().orElse(null);
    }
    static Status status(String id) {
        if(id==null || id.isBlank() || ELIGIBLE==null || DONATED==null || ITEM_ID==null) return null;
        try {
            var api=MuseumAPI.INSTANCE;
            String wrapped=(String)ITEM_ID.invoke(SkyBlockId.Companion,id);
            if(!Boolean.TRUE.equals(ELIGIBLE.invoke(api,wrapped))) return null;
            // The API also resolves credit from donated upgrades and complete armor sets,
            // including items that have since been retrieved from the Museum.
            if(Boolean.TRUE.equals(DONATED.invoke(api,wrapped))) return Status.DONATED;
            var stored=MuseumStorage.INSTANCE.getRawData();
            boolean synced=stored.getMilestone()>0 || stored.getCategories().values().stream().anyMatch(items->!items.isEmpty());
            return synced?Status.NOT_DONATED:Status.UNSYNCED;
        } catch(ReflectiveOperationException | LinkageError ignored) {
            return Status.UNSYNCED;
        }
    }
    private MuseumItemInfo() {}
}
