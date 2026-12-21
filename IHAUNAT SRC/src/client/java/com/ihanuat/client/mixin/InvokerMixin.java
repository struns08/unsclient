package com.ihanuat.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface InvokerMixin {
    @Invoker("startAttack")
    boolean ihanuat$invokeStartAttack();
}