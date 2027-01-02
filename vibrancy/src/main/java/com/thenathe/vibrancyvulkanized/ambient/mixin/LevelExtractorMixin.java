package com.thenathe.vibrancyvulkanized.ambient.mixin;

import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.api.WorkNames;
import com.thenathe.vibrancyvulkanized.ambient.AmbientLight;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Changes of blocks, and of light that comes with a chunk. {@code setSectionDirty}, which all of them end up in, is left alone:
 * mods with moving lights call it for every section around those many times a second, and nothing in the level is different then.
 */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Inject(method = "setBlockDirty(Lnet/minecraft/core/BlockPos;Z)V", at = @At("HEAD"))
    private void onBlockChanged(BlockPos pos, boolean playerChanged, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        AmbientLight.blocksChanged(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        SurfaceShading.blocksChanged(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
    }

    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void onBlocksChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        AmbientLight.blocksChanged(minX, minY, minZ, maxX, maxY, maxZ);
        SurfaceShading.blocksChanged(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Inject(method = "setSectionRangeDirty", at = @At("HEAD"))
    private void onSectionsChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        try (var ignored = WorkNames.zone("Lightwork light")) {
            sectionsArrived(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    @Unique
    private static void sectionsArrived(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        SectionPos.betweenClosedStream(minX, minY, minZ, maxX, maxY, maxZ).forEach(pos -> AmbientLight.sectionChanged(pos.x(), pos.y(), pos.z()));
        SurfaceShading.blocksChanged(SectionPos.sectionToBlockCoord(minX), SectionPos.sectionToBlockCoord(minY), SectionPos.sectionToBlockCoord(minZ),
                SectionPos.sectionToBlockCoord(maxX, 15), SectionPos.sectionToBlockCoord(maxY, 15), SectionPos.sectionToBlockCoord(maxZ, 15));
    }
}
