package com.thenathe.headroom.mixin.client.leaves;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.headroom.culling.LeafCulling;
import com.thenathe.litelights.api.VulkanOnly;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws leaves without their holes the way Sodium does with Fast leaves, but only those that leaf culling names. */
@Mixin(BlockRenderer.class)
abstract class BlockRendererMixin extends AbstractBlockRenderContext {
    @ModifyExpressionValue(method = "renderModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;forceOpaque(ZLnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean headroom$closeHoles(boolean isOpaque, BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin) {
        return isOpaque || !VulkanOnly.switchedOff() && LeafCulling.isOpaque(level, pos, state);
    }
}
