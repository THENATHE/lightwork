package com.thenathe.lightwork.lighting.mixin.collection;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.culling.FaceCulling;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The one hook into Sodium's choice of faces. {@link FaceCulling} weighs what the lights need, which the lighting module tells it at
 * the start, against what leaf culling leaves out.
 */
@Mixin(AbstractBlockRenderContext.class)
public class AbstractBlockRenderContextMixin {
    @Shadow
    protected BlockAndTintGetter level;

    @Shadow
    protected BlockState state;

    @Shadow
    protected BlockPos pos;

    @ModifyExpressionValue(
            method = "shouldDrawSide",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
    )
    private BlockState keepNeighbor(BlockState neighbor, @Share("neighbor") LocalRef<BlockState> found) {
        found.set(neighbor);
        return neighbor;
    }

    /** Around the whole method, as More Culling answers in it before Sodium has looked at the neighbor. */
    @WrapMethod(method = "shouldDrawSide")
    private boolean shouldDrawSide(Direction face, Operation<Boolean> sodium, @Share("neighbor") LocalRef<BlockState> found) {
        boolean original = sodium.call(face);
        if (VulkanOnly.switchedOff()) {
            return original;
        }

        BlockState neighborBlockState = found.get();
        if (neighborBlockState == null) {
            neighborBlockState = level.getBlockState(pos.relative(face));
        }
        return FaceCulling.isDrawn(original, level, pos, state, face, neighborBlockState);
    }
}
