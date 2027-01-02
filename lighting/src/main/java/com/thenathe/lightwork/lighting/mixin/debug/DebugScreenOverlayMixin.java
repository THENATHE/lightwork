package com.thenathe.lightwork.lighting.mixin.debug;

import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.debug.LightingDebugInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

@Mixin(DebugScreenOverlay.class)
public class DebugScreenOverlayMixin {
    @Inject(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;nextStratum()V",
                    ordinal = 1
            )
    )
    private void extractRenderState(
            GuiGraphicsExtractor graphics,
            CallbackInfo ci,
            @Local Collection<ResourceKey<DebugScreenEntry>> visibleEntries
    ) {
        if (!VulkanOnly.switchedOff() && visibleEntries.contains(Lighting.debugInfo)) {
            LightingDebugInfo.displayExtra(graphics);
        }
    }
}
