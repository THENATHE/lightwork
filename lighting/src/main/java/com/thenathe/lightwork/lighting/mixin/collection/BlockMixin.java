package com.thenathe.lightwork.lighting.mixin.collection;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.BlockLightType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public class BlockMixin {
    @ModifyReturnValue(
            method = "shouldRenderFace",
            at = @At("RETURN")
    )
    private static boolean shouldRenderFace(
            boolean original,
            @Local(argsOnly = true, ordinal = 1) BlockState neighborState
    ) {
        if (!original && !VulkanOnly.switchedOff()) {
            if (BlockLightType.Raytraced.registry.containsKey(neighborState)) {
                return true;
            }
        }

        return original;
    }
}
