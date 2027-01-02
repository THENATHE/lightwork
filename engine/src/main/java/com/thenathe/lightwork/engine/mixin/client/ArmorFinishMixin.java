package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.TinyLayers;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EquipmentLayerRenderer.class)
abstract class ArmorFinishMixin {
    @ModifyExpressionValue(method = "renderLayers*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;hasFoil()Z"))
    private boolean lightwork$skipGlint(boolean hasGlint) {
        return hasGlint && (VulkanOnly.switchedOff() || !TinyLayers.skipsShimmer());
    }

    @ModifyExpressionValue(method = "renderLayers*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
    private @Nullable Object lightwork$skipTrim(@Nullable Object trim) {
        return trim != null && !VulkanOnly.switchedOff() && TinyLayers.skipsDetail() ? null : trim;
    }
}
