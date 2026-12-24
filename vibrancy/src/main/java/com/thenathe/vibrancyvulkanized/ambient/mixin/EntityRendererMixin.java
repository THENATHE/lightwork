package com.thenathe.vibrancyvulkanized.ambient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.ambient.AmbientLight;
import com.thenathe.vibrancyvulkanized.ambient.EntityIllumination;
import com.thenathe.vibrancyvulkanized.dynamic.OwnLights;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @ModifyReturnValue(method = "getPackedLightCoords", at = @At("RETURN"))
    private int addAmbientLight(int coords, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) float partialTick) {
        if (VulkanOnly.switchedOff()) {
            return coords;
        }

        Vec3 position = entity.getLightProbePosition(partialTick);
        // the rest is drawn in colour
        float bounceShare = 1 - EntityIllumination.strengthAt(position.x, position.y, position.z);
        return OwnLights.lightCoords(entity, position, AmbientLight.lightCoords(position.x, position.y, position.z, coords, bounceShare));
    }
}
