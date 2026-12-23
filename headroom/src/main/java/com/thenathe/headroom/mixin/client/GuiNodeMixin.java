package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.client.ClientRows;
import com.thenathe.headroom.client.LayerList;
import java.util.ArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.state.gui.GuiRenderState$Node")
abstract class GuiNodeMixin {
    @WrapOperation(method = {"addItem", "addText", "addPicturesInPictureState", "addGuiElement"},
            at = @At(value = "NEW", target = "()Ljava/util/ArrayList;"), require = 4)
    private ArrayList<?> headroom$mapLayer(Operation<ArrayList<?>> original) {
        return ClientRows.FAST_GUI.isActive() ? new LayerList<>() : original.call();
    }
}
