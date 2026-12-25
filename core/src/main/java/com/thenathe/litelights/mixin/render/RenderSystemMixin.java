package com.thenathe.litelights.mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.feature.water.WaterRenderer;
import com.thenathe.litelights.render.hdr.HdrOutput;
import com.thenathe.litelights.render.pipeline.EarlyPipelines;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.ReflectionVariants;
import com.thenathe.litelights.render.pipeline.TracedSunVariants;
import com.thenathe.litelights.render.shadow.ShadowCasterPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla binds its default uniforms (projection, fog, globals, lighting) on every pass that draws
 * world or GUI geometry, and Sodium draws into those same passes. Binding LiteLights' uniforms at the
 * same moment reaches all of them with one hook and no Sodium internals. Water's own uniform block
 * rides along the same way.
 *
 * <p>The device's creation is also where LiteLights learns the graphics backend and decides whether
 * it runs this session (VulkanOnly).
 */
@Mixin(RenderSystem.class)
abstract class RenderSystemMixin {
    @Inject(method = "initRenderer", at = @At("TAIL"))
    private static void litelights$createResources(GpuDevice device, CallbackInfo callback) {
        LiteLightsClient.deviceCreated(device);
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LiteLightsRenderer.get().createDeviceResources();
        WaterRenderer.get().createDeviceResources();
    }

    @Inject(method = "shutdownRenderer", at = @At("HEAD"))
    private static void litelights$releaseResources(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LiteLightsClient.deviceClosing();
    }

    /** After every resource reload. */
    @Inject(method = "setCurrentPipelineCache", at = @At("TAIL"))
    private static void litelights$followPipelineCache(PipelineCache pipelineCache, CallbackInfoReturnable<PipelineCache> callback) {
        if (!VulkanOnly.switchedOff()) {
            EarlyPipelines.cacheReplaced(pipelineCache);
            HdrOutput.shadersLoaded();
        }
    }

    @Inject(method = "bindDefaultUniforms", at = @At("TAIL"))
    private static void litelights$bindLiteUniforms(RenderPass renderPass, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        if (ShadowCasterPass.skipsDefaultBindings(renderPass)) {
            // The mob shadow map's replayed draws: their pass already has what the casters need.
            return;
        }
        RenderPass bindings = GuardedRenderPass.forDefaultBindings(renderPass);
        LiteLightsRenderer.get().bindUniforms(bindings);
        WaterRenderer.get().bind(bindings);
    }

    /**
     * With a ray traced sun, whatever shades the world is drawn with a pipeline that can send rays, and with reflections
     * other than Current, what mirrors with one that has them.
     */
    @WrapMethod(method = "getCompiledPipelineNullable")
    private static CompiledRenderPipeline litelights$drawWithVariants(RenderPipeline pipeline, RenderPassLayout.Subpass subpass,
        Operation<CompiledRenderPipeline> original) {
        if (VulkanOnly.switchedOff()) {
            return original.call(pipeline, subpass);
        }
        RenderPipeline mirroring = ReflectionVariants.inPlaceOf(pipeline, subpass);
        if (mirroring != pipeline && !litelights$compiles(mirroring, subpass, original)) {
            ReflectionVariants.failed(mirroring);
            mirroring = pipeline;
        }
        CompiledRenderPipeline traced = TracedSunVariants.compiledFor(mirroring, variant -> original.call(variant, subpass));
        return traced != null ? traced : original.call(mirroring, subpass);
    }

    /**
     * Whether the driver takes the shader of a mirroring pipeline. With a ray traced sun it is the sun's variant of it that
     * is drawn, so that is the one asked for: asking for the mirroring one itself has the game compile it in this frame, to
     * draw nothing with. Only if the sun's variant fails is it compiled after all, to tell whose shader was rejected.
     */
    @Unique
    private static boolean litelights$compiles(RenderPipeline mirroring, RenderPassLayout.Subpass subpass,
        Operation<CompiledRenderPipeline> original) {
        RenderPipeline drawn = TracedSunVariants.inPlaceOf(mirroring);
        return drawn != mirroring && original.call(drawn, subpass) != null || original.call(mirroring, subpass) != null;
    }
}
