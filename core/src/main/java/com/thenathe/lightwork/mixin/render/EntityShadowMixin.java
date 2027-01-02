package com.thenathe.lightwork.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.thenathe.lightwork.api.RoundShadows;
import com.thenathe.lightwork.api.VulkanOnly;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla's round shadow under entities, as far as {@link RoundShadows} leaves it. Where a real shadow takes
 * its place, vanilla's "Entity Shadows" option reads as off for this entity: the render state gets no shadow
 * pieces, exactly as with the option off, and the saved option is never changed. Where the real one is fading,
 * the pieces get fainter instead.
 *
 * <p>On another backend than Vulkan there are no real shadows, neither Lightwork's nor the lighting module's, and the
 * game's stay as they are.
 */
@Mixin(EntityRenderer.class)
abstract class EntityShadowMixin {
    @ModifyExpressionValue(method = "extractShadow",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;"))
    private Object lightwork$hideRoundShadow(Object entityShadows, @Local(argsOnly = true) EntityRenderState state,
        @Share("remaining") LocalFloatRef remaining) {
        if (VulkanOnly.switchedOff()) {
            return entityShadows;
        }
        remaining.set(Boolean.FALSE.equals(entityShadows) ? 0.0f : RoundShadows.remaining(state));
        return remaining.get() > 0.0f ? entityShadows : Boolean.FALSE;
    }

    @Inject(method = "extractShadow", at = @At("RETURN"))
    private void lightwork$fadeRoundShadow(CallbackInfo callback, @Local(argsOnly = true) EntityRenderState state,
        @Share("remaining") LocalFloatRef remaining) {
        if (!VulkanOnly.switchedOff() && remaining.get() < 1.0f && !state.shadowPieces.isEmpty()) {
            RoundShadows.fade(state, remaining.get());
        }
    }
}
