package com.thenathe.lightwork.lighting.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.lighting.ambient.CutoutDepth;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sodium draws solid and cutout terrain in one go, which the GPU breakdown tells apart. Before both comes {@link CutoutDepth}. */
@Mixin(SodiumWorldRenderer.class)
public class TerrainLayerNamesMixin {
    @WrapOperation(
            method = "drawChunkLayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/SodiumWorldRenderer;renderLayer(Lnet/caffeinemc/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;DDDLnet/caffeinemc/mods/sodium/client/util/FogParameters;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/oit/OitStage;Z)V"
            )
    )
    private void nameLayer(
            SodiumWorldRenderer renderer, ChunkRenderMatrices matrices, TerrainRenderPass layer, double x, double y, double z,
            FogParameters fog, RenderPass pass, OitStage oitStage, boolean isLast, Operation<Void> original
    ) {
        if (layer == DefaultTerrainRenderPasses.TRANSLUCENT) {
            original.call(renderer, matrices, layer, x, y, z, fog, pass, oitStage, isLast);
            return;
        }

        if (layer == DefaultTerrainRenderPasses.SOLID && oitStage == null) {
            GpuSections.push("terrain, cutout depth");
            CutoutDepth.draw(() -> original.call(renderer, matrices, DefaultTerrainRenderPasses.CUTOUT, x, y, z, fog, pass, oitStage, isLast));
            GpuSections.pop();
        }

        GpuSections.push(layer == DefaultTerrainRenderPasses.CUTOUT ? "terrain, cutout" : "terrain, solid");
        original.call(renderer, matrices, layer, x, y, z, fog, pass, oitStage, isLast);
        GpuSections.pop();

        if (layer == DefaultTerrainRenderPasses.CUTOUT) {
            CutoutDepth.finish();
        }
    }
}
