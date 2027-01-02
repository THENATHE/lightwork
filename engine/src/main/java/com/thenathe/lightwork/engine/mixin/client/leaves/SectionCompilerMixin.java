package com.thenathe.lightwork.engine.mixin.client.leaves;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.culling.LeafCulling;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The same as {@link BlockRendererMixin} for the game's own meshing. Beside Sodium only ray tracing uses it, for the
 * meshes that rays are traced against.
 */
@Mixin(SectionCompiler.class)
abstract class SectionCompilerMixin {
    @WrapOperation(method = "compile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;forceOpaque(ZLnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean lightwork$closeHoles(boolean cutoutLeaves, BlockState state, Operation<Boolean> original,
                                        @Local(argsOnly = true) RenderSectionRegion region, @Local(ordinal = 2) BlockPos pos) {
        return original.call(cutoutLeaves, state) || !VulkanOnly.switchedOff() && LeafCulling.isOpaque(region, pos, state);
    }
}
