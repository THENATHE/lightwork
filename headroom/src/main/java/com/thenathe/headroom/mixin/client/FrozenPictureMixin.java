package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.thenathe.headroom.client.FrozenPicture;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class FrozenPictureMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    /** The window's own, which another part of the mod may stand a smaller one in for while the world is drawn. */
    @Shadow
    @Final
    private RenderTarget mainRenderTarget;

    @Unique
    private final FrozenPicture headroom$picture = new FrozenPicture();

    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private boolean headroom$showPicture(GameRenderer renderer) {
        if (VulkanOnly.switchedOff() || !headroom$picture.show(minecraft, mainRenderTarget)) {
            return true;
        }
        headroom$dropFrameGizmos();
        return false;
    }

    /**
     * The game hands hitboxes and its other debug shapes to the level renderer every frame, and only drawing the level takes
     * them out again. With the level not drawn they would pile up for as long as the menu stays open, and the first frame
     * after it would have more lines than a buffer can hold.
     */
    @Unique
    private void headroom$dropFrameGizmos() {
        ((LevelGizmosAccessor) minecraft.levelRenderer).headroom$renderThreadGizmos().drainGizmos();
    }

    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;blitEntityOutline()V"))
    private boolean headroom$keepOutline(LevelRenderer renderer) {
        return VulkanOnly.switchedOff() || !headroom$picture.isShown();
    }

    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V"))
    private boolean headroom$keepEffects(GameRenderer renderer) {
        return VulkanOnly.switchedOff() || !headroom$picture.isShown();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V", shift = At.Shift.AFTER))
    private void headroom$keepPicture(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            headroom$picture.drawn(minecraft, mainRenderTarget);
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void headroom$forgetPicture(CallbackInfo callback) {
        headroom$picture.forget();
    }
}
