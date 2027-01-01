package dev.uns.client;

import tech.thatgravyboat.skyblockapi.api.events.base.Subscription;
import tech.thatgravyboat.skyblockapi.api.events.info.TabWidgetChangeEvent;

/** Subscribe to the API's parsed status widgets as soon as they change. */
final class StatusUpdates {
    @Subscription
    private void slayerPurse(tech.thatgravyboat.skyblockapi.api.events.info.CurrencyUpdateEvent.Purse event) {
        SlayerSessionSummary.purse(event.getOld(),event.getNew());
    }
    @Subscription
    private void foragingXp(tech.thatgravyboat.skyblockapi.api.events.hypixel.SkillExpGainedEvent event) {
        ForagingTracker.skill(event);
    }
    @Subscription
    private void health(tech.thatgravyboat.skyblockapi.api.events.info.HealthActionBarWidgetChangeEvent event) {
        VisualFeatures.healthUpdate(event.getCurrent(),event.getMax());
    }
    @Subscription
    private void mana(tech.thatgravyboat.skyblockapi.api.events.info.ManaActionBarWidgetChangeEvent event) {
        VisualFeatures.manaUpdate(event.getCurrent(),event.getMax());
    }
    @Subscription
    private void vitality(tech.thatgravyboat.skyblockapi.api.events.info.VitalityActionBarWidgetChangeEvent event) {
        VisualFeatures.vitalityUpdate(event.getCurrent(),event.getMax());
    }
    @Subscription
    private void defence(tech.thatgravyboat.skyblockapi.api.events.info.DefenseActionBarWidgetChangeEvent event) {
        VisualFeatures.defenceUpdate(event.getCurrent());
    }
    @Subscription
    private void sacks(tech.thatgravyboat.skyblockapi.api.events.hypixel.SacksChangeEvent event) {
        ProfitTracker.sacks(event);
        ItemCollectionLog.sacks(event);
        DianaTracker.sacks(event);
    }
    @Subscription
    private void petWidget(TabWidgetChangeEvent event) {
        PetDisplay.widgetUpdate(event);
        VanquisherTracker.widgetUpdate(event);
    }
}
