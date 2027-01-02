package com.thenathe.lightwork.mixin.lightpost;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.LightworkRenderer;
import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.post.PostPassChain;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererLightPostMixin {
    /**
     * The hand's draws are prepared and its pass isn't open yet: the moment to draw the outline
     * around enchanted items in hand, underneath the hand itself. From here until the method ends
     * the hand's pass gets the hand frame, and bloom learns which depth the hand is drawn with.
     */
    @ModifyExpressionValue(
        method = "renderItemInHand",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private FeatureRenderDispatcher.PreparedFrame lightwork$enchantmentOutline(FeatureRenderDispatcher.PreparedFrame frame,
                                                                               @Local(argsOnly = true) GpuTextureView depthTextureView) {
        if (VulkanOnly.switchedOff()) {
            return frame;
        }
        LightworkRenderer.get().setDrawingHand(true);
        LightPost.get().beforeHand(frame, depthTextureView);
        return frame;
    }

    /** The hand's items are about to be submitted: count the enchantment outline's markers afresh. */
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void lightwork$beginHand(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightPost.get().markers().beginHand();
    }

    @Inject(method = "renderItemInHand", at = @At("TAIL"))
    private void lightwork$handDrawn(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightworkRenderer.get().setDrawingHand(false);
    }

    /**
     * Every way out, the early ones too (third person, a hidden HUD): what follows, the GUI's
     * player preview included, isn't the first-person hand.
     */
    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void lightwork$endHand(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightPost.get().markers().endHand();
    }

    /** The level, the hand and the screen overlays are drawn; the HUD comes next. */
    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void lightwork$finalPostStage(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        GameRenderer renderer = (GameRenderer) (Object) this;
        PostPassChain.runFinalStage(renderer.mainRenderTarget(), LightworkRenderer.get().frame());
    }
}
