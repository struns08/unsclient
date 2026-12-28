// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.
package dev.uns.client.kuudra;

import dev.uns.client.kuudra.KuudraCompat.*;

public class FreshTimer {
    public static final Feature instance = new Feature("freshTimer");

    public static final SettingBool send = new SettingBool(false, "send", instance.key());
    public static final SettingString message = new SettingString("/pc FRESH!", "message", instance.key());

    public static void onChatMsg(ChatMsgEvent event) {
        if (instance.isActive() && event.msg().equals("Your Fresh Tools Perk bonus doubles your building speed for the next 10 seconds!") && Utils.isInKuudra()) {
            if (send.value() && !message.value().isEmpty()) {
                Utils.sendMessage(message.value());
            }
        }
    }
}
