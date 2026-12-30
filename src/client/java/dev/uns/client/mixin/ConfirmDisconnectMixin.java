package dev.uns.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.uns.client.UnsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PauseScreen.class)
abstract class ConfirmDisconnectMixin {
    @WrapOperation(method="createPauseMenu",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/Button;builder(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/components/Button$OnPress;)Lnet/minecraft/client/gui/components/Button$Builder;"))
    private Button.Builder uns$confirm(Component text,Button.OnPress action,Operation<Button.Builder> original) {
        if(!(text.getContents() instanceof TranslatableContents contents) || !contents.getKey().equals("menu.disconnect")) return original.call(text,action);
        return original.call(text,(Button.OnPress)button->{
            var mc=Minecraft.getInstance();
            if(!UnsClient.STATS.flag("confirmDisconnect",false)) {action.onPress(button);return;}
            var previous=(PauseScreen)(Object)this;var connection=mc.getConnection();
            mc.gui.setScreen(new ConfirmScreen(confirm->{
                if(mc.getConnection()!=connection) return;
                mc.gui.setScreen(previous);
                if(confirm) action.onPress(button);
            },Component.literal("Disconnect?"),Component.literal("Are you sure you want to leave this server?")));
        });
    }
}
