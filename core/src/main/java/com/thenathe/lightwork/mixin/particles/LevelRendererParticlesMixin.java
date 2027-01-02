package com.thenathe.lightwork.mixin.particles;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.particles.ParticlesOverMist;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The two moments of the level that ParticlesOverMist needs: its translucent draws, and its end before the draws are let go. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererParticlesMixin {
    @WrapMethod(method = "executeClassicTransparency")
    private void lightwork$holdBackParticles(ChunkSectionsToRender chunkSectionsToRender,
                                              ChunkSectionsToRender.@Nullable ImprovedFogTextures improvedFogTextures,
                                              FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, boolean hasWaterMask,
                                              Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(chunkSectionsToRender, improvedFogTextures, featureFrame, renderPass, hasWaterMask);
            return;
        }
        ParticlesOverMist.get().beginTranslucent();
        try {
            original.call(chunkSectionsToRender, improvedFogTextures, featureFrame, renderPass, hasWaterMask);
        } finally {
            ParticlesOverMist.get().endTranslucent();
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;close()V"))
    private void lightwork$drawParticlesOverMist(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            ParticlesOverMist.get().drawWaiting();
        }
    }
}
