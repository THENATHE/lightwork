package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.charts.ChartControls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The charts are asked first for clicks and for the wheel, as they are drawn on top of any screen. */
@Mixin(MouseHandler.class)
abstract class ChartMouseMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    private @Nullable MouseButtonInfo activeButton;

    /** After the keys that work everywhere, such as the one for screenshots, which can be mouse buttons too. */
    @ModifyExpressionValue(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;handleGlobalKeyPress(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)Z"))
    private boolean lightwork$press(boolean isHandled, @Local(argsOnly = true) MouseButtonInfo button) {
        if (isHandled || !ChartControls.press(button.button())) {
            return isHandled;
        }
        // or the screen would be told of a drag
        activeButton = null;
        return true;
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void lightwork$release(long window, MouseButtonInfo button, int action, CallbackInfo callback) {
        if (action == 0 && ChartControls.release(button.button())) {
            callback.cancel();
        }
    }

    @WrapMethod(method = "onScroll")
    private void lightwork$scroll(long window, double across, double up, Operation<Void> original) {
        if (minecraft.gui.overlay() != null || !ChartControls.scroll(up)) {
            original.call(window, across, up);
        }
    }
}
