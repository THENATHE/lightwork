package com.thenathe.lightwork.mixin.skyfog;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.frame.ShownWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla's rain and snow sheets (drawn when Lightwork's own rain isn't) fall as hard as the shown
 * weather: with the Dynamic clouds they ease in under the closing clouds like Lightwork's own.
 */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherSheetsMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float lightwork$shownRain(ClientLevel level, float partialTicks, Operation<Float> original) {
        if (VulkanOnly.switchedOff()) {
            return original.call(level, partialTicks);
        }
        return ShownWeather.rain(level, partialTicks);
    }
}
