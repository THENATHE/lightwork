package com.thenathe.litelights.mixin.lightpost;

import com.thenathe.litelights.render.feature.lightpost.LightPost;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.OversizedItemRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.OversizedItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An item larger than a slot has a texture for itself, and gets its outline from that. */
@Mixin(OversizedItemRenderer.class)
abstract class OversizedItemRendererMixin {
    @Inject(method = "blitTexture(Lnet/minecraft/client/renderer/state/gui/pip/OversizedItemRenderState;Lnet/minecraft/client/renderer/state/gui/GuiRenderState;)V",
        at = @At("TAIL"), require = 0)
    private void litelights$noteItem(OversizedItemRenderState state, GuiRenderState guiState, CallbackInfo callback) {
        LightPost.get().menuOutlines().itemDrawn(state.guiItemRenderState(), ((PictureTextureAccessor) this).litelights$textureView(), 0.0f, 1.0f, 1.0f, 0.0f,
            new ScreenRectangle(state.x0(), state.y0(), state.x1() - state.x0(), state.y1() - state.y0()));
    }
}
