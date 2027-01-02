package com.thenathe.lightwork.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.gui.DebugColumnExtent;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.renderer.Rect2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notes the box each group of debug lines is drawn in, as the column draws it, so the progress
 * display can go under lines pinned to show always (gui.WorkProgressHud). Changes nothing drawn.
 * Not required: beside a mod that draws the debug screen its own way the display simply doesn't
 * step under pinned lines, rather than the game not starting.
 */
@Mixin(DebugColumn.class)
abstract class DebugColumnMixin implements DebugColumnExtent {
    @Unique
    private int lightwork$left = Integer.MAX_VALUE;
    @Unique
    private int lightwork$right;
    @Unique
    private int lightwork$bottom;

    @Inject(method = {"newFrame", "clear"}, at = @At("HEAD"), require = 0)
    private void lightwork$forgetLines(CallbackInfo info) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        lightwork$left = Integer.MAX_VALUE;
        lightwork$right = 0;
        lightwork$bottom = 0;
    }

    @ModifyExpressionValue(method = "add", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/debug/DebugGroupContents;extract(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/components/debug/DebugColumn$Side;I)Lnet/minecraft/client/renderer/Rect2i;"), require = 0)
    private Rect2i lightwork$noteLines(Rect2i drawn) {
        if (VulkanOnly.switchedOff()) {
            return drawn;
        }
        lightwork$left = Math.min(lightwork$left, drawn.getX());
        lightwork$right = Math.max(lightwork$right, drawn.getX() + drawn.getWidth());
        lightwork$bottom = Math.max(lightwork$bottom, drawn.getY() + drawn.getHeight());
        return drawn;
    }

    @Override
    public int lightwork$left() {
        return lightwork$left;
    }

    @Override
    public int lightwork$right() {
        return lightwork$right;
    }

    @Override
    public int lightwork$bottom() {
        return lightwork$bottom;
    }
}
