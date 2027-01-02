package com.thenathe.lightwork.engine.mixin.client.leaves;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.culling.FaceCulling;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leaf culling in the game's own meshing, which ray tracing uses, see {@link SectionCompilerMixin}. */
@Mixin(ModelBlockRenderer.class)
abstract class ModelBlockRendererMixin {
    @ModifyReturnValue(method = "shouldRenderFace", at = @At("RETURN"))
    private boolean lightwork$cullLeaves(boolean isWanted, BlockAndTintGetter level, BlockState state, Direction face, BlockPos neighbourPos) {
        if (!isWanted || VulkanOnly.switchedOff()) {
            return isWanted;
        }
        return FaceCulling.isDrawn(true, level, neighbourPos.relative(face.getOpposite()), state, face, level.getBlockState(neighbourPos));
    }
}
