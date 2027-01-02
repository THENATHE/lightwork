package com.thenathe.lightwork.lighting.mixin.render;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.Lighting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Inject(
            method = "executeClassicTransparency",
            at = @At("HEAD")
    )
    private void rememberTranslucentPass(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        Lighting.beginTranslucent(pass);
    }

    @Inject(
            method = "executeOit",
            at = @At("RETURN")
    )
    private void lightTranslucentSurfaces(CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        Lighting.renderAfterImprovedTransparency(Minecraft.getInstance().gameRenderer.mainRenderTarget(), targets.waterMask.get().getColorTextureView());
    }
}
