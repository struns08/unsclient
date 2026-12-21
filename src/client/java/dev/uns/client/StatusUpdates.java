package dev.uns.client;

import net.minecraft.client.Minecraft;
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription;
import tech.thatgravyboat.skyblockapi.api.events.info.HealthActionBarWidgetChangeEvent;
import tech.thatgravyboat.skyblockapi.api.events.info.ManaActionBarWidgetChangeEvent;

/** Subscribe to the API's parsed status widgets as soon as they change. */
final class StatusUpdates {
    @Subscription
    private void health(HealthActionBarWidgetChangeEvent event) {
        var client=Minecraft.getInstance();
        int value=event.getCurrent(),max=event.getMax();
        if(client.isSameThread()) VisualFeatures.healthUpdate(value,max);
        else client.execute(()->VisualFeatures.healthUpdate(value,max));
    }

    @Subscription
    private void mana(ManaActionBarWidgetChangeEvent event) {
        var client=Minecraft.getInstance();
        int value=event.getCurrent(),max=event.getMax();
        if(client.isSameThread()) VisualFeatures.manaUpdate(value,max);
        else client.execute(()->VisualFeatures.manaUpdate(value,max));
    }
}
