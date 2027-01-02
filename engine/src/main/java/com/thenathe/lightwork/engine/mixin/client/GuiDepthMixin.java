package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.ScreenClears;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The second of two clears in a row, with nothing in between that writes depth: the screen is drawn without any. */
@Mixin(GuiRenderer.class)
abstract class GuiDepthMixin {
    @WrapWithCondition(method = "draw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private boolean lightwork$clearOnce(CommandEncoder encoder, GpuTexture depth, double value) {
        return VulkanOnly.switchedOff() || ScreenClears.isNeeded();
    }
}
