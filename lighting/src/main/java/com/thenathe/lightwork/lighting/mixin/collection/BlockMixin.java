package com.thenathe.lightwork.lighting.mixin.collection;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.BlockLightType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Block.class)
public class BlockMixin {
    /** Around the whole method, as other mods answer in it before the game does. */
    @WrapMethod(method = "shouldRenderFace")
    private static boolean shouldRenderFace(BlockState state, BlockState neighborState, Direction face, Operation<Boolean> game) {
        boolean original = game.call(state, neighborState, face);
        if (!original && !VulkanOnly.switchedOff()) {
            if (BlockLightType.Raytraced.registry.containsKey(neighborState)) {
                return true;
            }
        }

        return original;
    }
}
