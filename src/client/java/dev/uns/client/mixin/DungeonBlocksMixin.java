package dev.uns.client.mixin;

import dev.uns.client.dungeon.DungeonManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class DungeonBlocksMixin {
    @Inject(method="setServerVerifiedBlockState",at=@At("HEAD"))
    private void uns$devices(BlockPos pos,BlockState state,int flags,CallbackInfo ci) {
        if(DungeonManager.active()) DungeonManager.block(pos,((ClientLevel)(Object)this).getBlockState(pos),state);
    }
}
