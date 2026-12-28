package com.thenathe.litelights.mixin.shapes;

import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.renderer.entity.layers.WolfArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The cracks are drawn right on the armour, so they get its shape. */
@Mixin(WolfArmorLayer.class)
abstract class WolfArmorLayerMixin {
    @Inject(method = "maybeRenderCracks", at = @At("HEAD"))
    private void litelights$startCracks(CallbackInfo callback) {
        LayerShapes.startOnEquipment();
    }

    @Inject(method = "maybeRenderCracks", at = @At("RETURN"))
    private void litelights$endCracks(CallbackInfo callback) {
        LayerShapes.end();
    }
}
