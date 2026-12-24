package dev.uns.client;

import tech.thatgravyboat.skyblockapi.api.events.base.Subscription;
import tech.thatgravyboat.skyblockapi.api.events.info.TabWidgetChangeEvent;

/** Subscribe to the API's parsed status widgets as soon as they change. */
final class StatusUpdates {
    @Subscription
    private void health(tech.thatgravyboat.skyblockapi.api.events.info.HealthActionBarWidgetChangeEvent event) {
        VisualFeatures.healthUpdate(event.getCurrent(),event.getMax());
    }
    @Subscription
    private void mana(tech.thatgravyboat.skyblockapi.api.events.info.ManaActionBarWidgetChangeEvent event) {
        VisualFeatures.manaUpdate(event.getCurrent(),event.getMax());
    }
    @Subscription
    private void petWidget(TabWidgetChangeEvent event) {
        PetDisplay.widgetUpdate(event);
    }
}
