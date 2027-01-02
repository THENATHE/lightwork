package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.FreeCursor;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Escape gives the free cursor back to the camera first, and only opens the menu after that. */
@Mixin(KeyboardHandler.class)
abstract class FreeCursorMixin {
    @WrapOperation(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;pauseGame(Z)V"))
    private void lightwork$giveBackCursor(Minecraft minecraft, boolean isWithoutMenu, Operation<Void> original) {
        if (isWithoutMenu || !FreeCursor.giveBack()) {
            original.call(minecraft, isWithoutMenu);
        }
    }
}
