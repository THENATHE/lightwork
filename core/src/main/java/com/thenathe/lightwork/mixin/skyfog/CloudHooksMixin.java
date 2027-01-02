package com.thenathe.lightwork.mixin.skyfog;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.skyfog.LightworkClouds;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Without Improved Transparency, Lightwork's clouds go in before the particles and whatever else
 * vanilla draws after translucent terrain (CloudRendererHooksMixin then skips the later call). With
 * it, 26.4 draws the clouds into a target of their own before the level, and there is nothing to move.
 */
@Mixin(LevelRenderer.class)
abstract class CloudHooksMixin {
    @WrapOperation(method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucentAfterTerrain(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void lightwork$cloudsBeforeParticles(FeatureRenderDispatcher.PreparedFrame frame, RenderPass pass, Operation<Void> original) {
        if (!VulkanOnly.switchedOff() && LightworkClouds.get().activeThisFrame()) {
            LightworkClouds.get().renderBeforeParticles(pass);
        }
        original.call(frame, pass);
    }
}
