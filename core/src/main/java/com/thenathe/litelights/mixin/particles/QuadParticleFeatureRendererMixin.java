package com.thenathe.litelights.mixin.particles;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.particles.ParticlesOverMist;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the particles that are drawn after the mist out of the level's translucent draws (see ParticlesOverMist). */
@Mixin(QuadParticleFeatureRenderer.class)
abstract class QuadParticleFeatureRendererMixin {
    @Inject(
        method = "executeGroup(Lnet/minecraft/client/renderer/feature/FeatureFrameContext;Lnet/minecraft/client/renderer/oit/OitStage;Lcom/mojang/renderpearl/api/commands/RenderPass;ILjava/util/List;Z)V",
        at = @At("HEAD"))
    private void litelights$beginGroup(FeatureFrameContext context, @Nullable OitStage stage, RenderPass renderPass, int group,
                                       List<QuadParticleFeatureRenderer.Submit> submits, boolean strictlyOrdered, CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            ParticlesOverMist.get().beginGroup((QuadParticleFeatureRenderer) (Object) this, context, group, submits, strictlyOrdered);
        }
    }

    @ModifyExpressionValue(method = "drawLayers", at = @At(value = "INVOKE", target = "Ljava/util/Map;entrySet()Ljava/util/Set;"))
    private static Set<Map.Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw>> litelights$layersToDraw(
        Set<Map.Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw>> layers) {
        return VulkanOnly.switchedOff() ? layers : ParticlesOverMist.get().layersToDraw(layers);
    }
}
