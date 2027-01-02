package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.SignLines;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractSignRenderer.class)
abstract class SignTextMixin {
    @WrapWithCondition(method = "submitSignText", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitText(Lcom/mojang/blaze3d/vertex/PoseStack;FFLnet/minecraft/util/FormattedCharSequence;ZLnet/minecraft/client/gui/Font$DisplayMode;IIII)V"))
    private boolean lightwork$skipEmptyLine(SubmitNodeCollector collector, PoseStack pose, float x, float y, FormattedCharSequence line,
                                           boolean hasShadow, Font.DisplayMode mode, int light, int color, int background, int outline) {
        return VulkanOnly.switchedOff() || SignLines.isDrawn(line);
    }
}
