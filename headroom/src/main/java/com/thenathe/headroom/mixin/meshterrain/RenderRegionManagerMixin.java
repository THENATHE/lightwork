package com.thenathe.headroom.mixin.meshterrain;

import com.thenathe.headroom.meshterrain.MeshTerrain;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.Collection;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderRegionManager.class)
abstract class RenderRegionManagerMixin {
    @Inject(
            method = "uploadResults(Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;Ljava/util/Collection;Lnet/caffeinemc/mods/sodium/client/render/chunk/UniformBufferManager;)V",
            at = @At("RETURN")
    )
    private void headroom$keepMeshlets(RenderRegion region, Collection<BuilderTaskOutput> results, UniformBufferManager uniforms, CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            MeshTerrain.keepMeshlets(region, results);
        }
    }
}
