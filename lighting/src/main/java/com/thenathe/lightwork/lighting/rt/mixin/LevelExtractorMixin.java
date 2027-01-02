package com.thenathe.lightwork.lighting.rt.mixin;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    /** Only reached by block changes that look different, unlike the section updates, which light changes cause as well. */
    @Inject(method = "setBlockDirty(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;setBlocksDirty(IIIIII)V"))
    private void onBlockChanged(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        RayTracing.blockChanged(pos);
    }
}
