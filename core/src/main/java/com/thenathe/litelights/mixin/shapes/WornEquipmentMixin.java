package com.thenathe.litelights.mixin.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EquipmentLayerRenderer.class)
abstract class WornEquipmentMixin {
    private static final String RENDER_LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
        + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;"
        + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)I";

    @Shadow
    @Final
    private EquipmentAssetManager equipmentAssets;

    @Inject(method = RENDER_LAYERS, at = @At("HEAD"))
    private void litelights$startShape(EquipmentClientInfo.LayerType layerType, ResourceKey<EquipmentAsset> equipmentAssetId, Model<?> model, Object state,
                                       ItemStack itemStack, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                                       @Nullable Identifier playerTextureOverride, int outlineColor, int order, CallbackInfoReturnable<Integer> callback) {
        if (!VulkanOnly.switchedOff()) {
            LayerShapes.startEquipment(equipmentAssets, equipmentAssetId, layerType, itemStack, playerTextureOverride, poseStack);
        }
    }

    @Inject(method = RENDER_LAYERS, at = @At("RETURN"))
    private void litelights$endShape(CallbackInfoReturnable<Integer> callback) {
        LayerShapes.end();
    }
}
