package com.thenathe.headroom.mixin.meshterrain;

import com.thenathe.headroom.meshterrain.MeshTerrain;
import com.thenathe.litelights.api.VulkanOnly;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSectionManager.class)
abstract class RenderSectionManagerMixin {
    /** Sodium has all its draws ready here, and the game hasn't begun a render pass yet. */
    @Inject(method = "prepareChunkRendering", at = @At("RETURN"))
    private void headroom$findHidden(ChunkRenderMatrices matrices, double x, double y, double z, boolean isIndexed, CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            var uniforms = ((SodiumWorldRendererAccessor) SodiumWorldRenderer.instance()).headroom$uniforms();
            MeshTerrain.findHidden(((RenderSectionManager) (Object) this).getRenderLists(), matrices, new CameraTransform(x, y, z), uniforms.getSectionTimeInfo());
        }
    }
}
