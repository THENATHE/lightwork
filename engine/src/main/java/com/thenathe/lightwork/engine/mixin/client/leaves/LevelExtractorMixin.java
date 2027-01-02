package com.thenathe.lightwork.engine.mixin.client.leaves;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.culling.LeafCulling;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A change at the border of a section can bring back leaf faces two blocks away, in a section the game would leave as it is. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Shadow
    private @Nullable ClientLevel level;

    @Shadow
    private void setSectionDirty(int sectionX, int sectionY, int sectionZ, boolean playerChanged) {
        throw new AssertionError();
    }

    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void lightwork$meshFartherLeaves(BlockPos pos, int updateFlags, CallbackInfo ci) {
        if (level != null && !VulkanOnly.switchedOff()) {
            boolean isByPlayer = (updateFlags & Block.UPDATE_IMMEDIATE) != 0;
            LeafCulling.forEachFartherSection(level, pos, (x, y, z) -> setSectionDirty(x, y, z, isByPlayer));
        }
    }
}
