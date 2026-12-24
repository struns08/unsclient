package dev.uns.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftUseAccess {
    @Accessor("rightClickDelay") void uns$setUseDelay(int delay);
    @Invoker("startUseItem") void uns$useItem();
}
