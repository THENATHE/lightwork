package com.thenathe.litelights.mixin.lightpost;

import com.thenathe.litelights.render.feature.lightpost.LightPost;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The enchantment outline around items in the hotbar and on screens (MenuOutlines). None of the hooks is required: beside a mod
 * that draws the GUI's items in another way they may find nothing, and MenuOutlines leaves the items their usual look then.
 */
@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Shadow
    @Final
    private GuiRenderState renderState;
    @Unique
    private boolean litelights$hasItems;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void litelights$beginScreen(CallbackInfo callback) {
        litelights$hasItems = !renderState.getItemModelIdentities().isEmpty();
    }

    @Inject(method = "submitBlitFromItemAtlas", at = @At("TAIL"), require = 0)
    private void litelights$noteItem(GuiItemRenderState item, GuiItemAtlas.SlotView slot, CallbackInfo callback) {
        LightPost.get().menuOutlines().itemDrawn(item, slot.textureView(), slot.u0(), slot.v0(), slot.u1(), slot.v1(),
            new ScreenRectangle(item.x(), item.y(), GuiRenderer.DEFAULT_ITEM_SIZE, GuiRenderer.DEFAULT_ITEM_SIZE));
    }

    @Inject(method = "prepareItemElements", at = @At("RETURN"), require = 0)
    private void litelights$drawGlows(CallbackInfo callback) {
        LightPost.get().menuOutlines().drawGlows();
    }

    @Inject(method = "prepare", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;sortElements(Ljava/util/Comparator;)V"), require = 0)
    private void litelights$arrangeLayers(CallbackInfo callback) {
        LightPost.get().menuOutlines().arrangeLayers();
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void litelights$endScreen(CallbackInfo callback) {
        if (litelights$hasItems) {
            LightPost.get().menuOutlines().screenDrawn();
        }
    }
}
