package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.api.GpuSections;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** So that what happens between the passes of the level and of the GUI counts as theirs. */
@Mixin(GameRenderer.class)
abstract class LevelStampsMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void lightwork$stampLevel(GameRenderer renderer, Operation<Void> original) {
        GpuSections.push("level");
        original.call(renderer);
        GpuSections.pop();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void lightwork$stampGui(GuiRenderer renderer, Operation<Void> original) {
        GpuSections.push("gui");
        original.call(renderer);
        GpuSections.pop();
    }
}
