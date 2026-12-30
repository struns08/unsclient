package dev.uns.client.mixin;

import dev.uns.client.ChatWaypoints;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatComponent.class)
abstract class ChatWaypointsMixin {
    @ModifyVariable(method={"addServerSystemMessage","addPlayerMessage"},at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Component uns$coordinateButton(Component message) {return ChatWaypoints.decorate(message);}
}
