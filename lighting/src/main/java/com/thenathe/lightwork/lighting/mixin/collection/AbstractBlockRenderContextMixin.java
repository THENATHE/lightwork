package com.thenathe.lightwork.lighting.mixin.collection;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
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

    @ModifyReturnValue(
            method = "shouldDrawSide",
            at = @At("RETURN")
    )
    private boolean shouldDrawSide(
            boolean original,
            Direction face,
            @Local(ordinal = 0) BlockState neighborBlockState
    ) {
        if (VulkanOnly.switchedOff()) {
            return original;
        }

        return FaceCulling.isDrawn(original, level, pos, state, face, neighborBlockState);
    }
}
