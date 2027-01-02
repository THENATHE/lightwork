package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.TinyLayers;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandLayer.class)
abstract class HeldItemMixin {
    @ModifyExpressionValue(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;isEmpty()Z"))
    private boolean lightwork$skipItem(boolean isEmpty) {
        return isEmpty || !VulkanOnly.switchedOff() && TinyLayers.skipsDetail();
    }
}
