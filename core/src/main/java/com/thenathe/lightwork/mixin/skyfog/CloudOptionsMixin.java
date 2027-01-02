package com.thenathe.lightwork.mixin.skyfog;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.skyfog.LightworkClouds;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The cloud style the frame is drawn with: Lightwork's own Clouds setting while Lightwork draws
 * the clouds. Only the frame's copy of the options changes; vanilla's saved option is untouched.
 */
@Mixin(Options.class)
abstract class CloudOptionsMixin {
    @ModifyExpressionValue(method = "extractRenderState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getCloudStatus()Lnet/minecraft/client/CloudStatus;"))
    private CloudStatus lightwork$cloudStatus(CloudStatus vanilla) {
        if (VulkanOnly.switchedOff()) {
            return vanilla;
        }
        return LightworkClouds.get().statusFor(vanilla);
    }
}
