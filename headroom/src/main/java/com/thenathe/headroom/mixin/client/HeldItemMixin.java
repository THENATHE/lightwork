package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.headroom.client.TinyLayers;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandLayer.class)
abstract class HeldItemMixin {
    @ModifyExpressionValue(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;isEmpty()Z"))
    private boolean headroom$skipItem(boolean isEmpty) {
        return isEmpty || !VulkanOnly.switchedOff() && TinyLayers.skipsDetail();
    }
}
