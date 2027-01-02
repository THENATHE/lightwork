package com.thenathe.lightwork.engine.mixin.charts;

import com.thenathe.lightwork.engine.charts.DebugPicture;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A new picture of the debug screen has to be there before the screen that shows it is drawn. */
@Mixin(GameRenderer.class)
abstract class PictureFrameMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void lightwork$drawPicture(CallbackInfo info) {
        DebugPicture.drawIfNew();
    }
}
