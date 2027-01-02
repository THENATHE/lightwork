package com.thenathe.lightwork.mixin.render;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.LightworkRenderer;
import com.thenathe.lightwork.render.api.RenderEvents;
import com.thenathe.lightwork.render.feature.particles.ParticleSystem;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * On 26.4 the sky renderer no longer owns a pass or a target: the level renderer hands it either the
 * sky's own pass (improved fog, drawn into the sky target and blitted in later) or the main pass
 * before terrain. RenderEvents.AFTER_SKY listeners draw into that same pass. The render scale
 * no longer needs a redirect here, since the pass's target comes from the frame graph.
 */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    /** Before the pass the sky is drawn in opens, while buffers may still be written. */
    @Inject(method = "prepare", at = @At("RETURN"))
    private void lightwork$beforeSkyPass(SkyRenderState state, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        ParticleSystem.get().prepareSky(LightworkRenderer.get().frame());
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void lightwork$afterSky(SkyRenderState state, RenderPass renderPass, Vector4f fogColor, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        RenderEvents.AFTER_SKY.invoker().afterSky(renderPass, LightworkRenderer.get().frame());
    }
}
