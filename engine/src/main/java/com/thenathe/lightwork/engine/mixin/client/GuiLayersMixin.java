package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.client.LayerList;
import java.util.List;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiRenderState.class)
abstract class GuiLayersMixin {
    @WrapOperation(method = "navigateToAboveHighestElementWithIntersectingBounds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;hasIntersection(Lnet/minecraft/client/gui/navigation/ScreenRectangle;Ljava/util/List;)Z"))
    private boolean lightwork$searchIfNeeded(GuiRenderState state, ScreenRectangle bounds, List<? extends ScreenArea> layer, Operation<Boolean> original) {
        return layer != null && LayerList.isCovered(bounds, layer, () -> original.call(state, bounds, layer));
    }
}
