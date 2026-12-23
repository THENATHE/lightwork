package com.thenathe.headroom.mixin.meshterrain;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.headroom.meshterrain.MeshTerrain;
import com.thenathe.litelights.api.VulkanOnly;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Everything Sodium prepared for a region stays as it is, so it can still draw it, now or in the next frame. */
@Mixin(DefaultChunkRenderer.class)
abstract class DefaultChunkRendererMixin {
    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/gpu/device/batch/MultiDrawBatch;draw(Lnet/caffeinemc/mods/sodium/client/gpu/device/context/DrawContext;)V"
            )
    )
    private void headroom$drawMeshlets(MultiDrawBatch batch, DrawContext context, Operation<Void> original,
                                       @Local(argsOnly = true) TerrainRenderPass terrainPass, @Local(argsOnly = true) CameraTransform camera,
                                       @Local(argsOnly = true) RenderPass pass, @Local ChunkRenderList sections) {
        if (VulkanOnly.switchedOff() || !MeshTerrain.draw(pass, terrainPass, sections, batch, camera)) {
            original.call(batch, context);
        }
    }

    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gpu/device/context/DrawContext;endDraw()V")
    )
    private void headroom$finish(DrawContext context, Operation<Void> original) {
        if (!VulkanOnly.switchedOff()) {
            MeshTerrain.finish();
        }
        original.call(context);
    }
}
