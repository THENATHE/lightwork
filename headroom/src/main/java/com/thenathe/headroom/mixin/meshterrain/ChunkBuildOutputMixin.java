package com.thenathe.headroom.mixin.meshterrain;

import com.thenathe.headroom.meshterrain.BuiltMeshlets;
import com.thenathe.headroom.meshterrain.MeshTerrain;
import com.thenathe.headroom.meshterrain.Meshlets;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Made at the end of building a section, on the thread that built it. */
@Mixin(ChunkBuildOutput.class)
abstract class ChunkBuildOutputMixin implements BuiltMeshlets {
    @Shadow
    @Final
    public Map<TerrainRenderPass, BuiltSectionMeshParts> meshes;

    @Unique
    private @Nullable Meshlets @Nullable [] headroom$meshlets;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$makeMeshlets(CallbackInfo callback) {
        headroom$meshlets = VulkanOnly.switchedOff() ? null : MeshTerrain.makeMeshlets(meshes);
    }

    @Override
    public @Nullable Meshlets headroom$meshlets(int pass) {
        return headroom$meshlets == null ? null : headroom$meshlets[pass];
    }
}
