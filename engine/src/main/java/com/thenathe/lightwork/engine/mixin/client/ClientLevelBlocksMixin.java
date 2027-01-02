package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.BlockChanges;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelBlocksMixin {
    /** Also called for blocks that changed shape and kept their state, as those of Joinery do. */
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void lightwork$noteUpdate(BlockPos pos, BlockState old, BlockState current, int flags, CallbackInfo callback) {
        BlockChanges.changed(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }
}
