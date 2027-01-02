package com.thenathe.lightwork.mixin.shapes;

import com.thenathe.lightwork.render.feature.shapes.LayerShapes;
import net.minecraft.client.renderer.entity.layers.WolfArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The cracks are drawn right on the armour, so they get its shape. */
@Mixin(WolfArmorLayer.class)
abstract class WolfArmorLayerMixin {
    @Inject(method = "maybeRenderCracks", at = @At("HEAD"))
    private void lightwork$startCracks(CallbackInfo callback) {
        LayerShapes.startOnEquipment();
    }

    @Inject(method = "maybeRenderCracks", at = @At("RETURN"))
    private void lightwork$endCracks(CallbackInfo callback) {
        LayerShapes.end();
    }
}
