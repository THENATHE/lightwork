package com.thenathe.lightwork.lighting.ambient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.lightwork.api.MovingLights;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.ambient.AmbientLight;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Particle.class)
abstract class ParticleMixin {
    @Shadow
    protected double x;
    @Shadow
    protected double y;
    @Shadow
    protected double z;

    @ModifyReturnValue(method = "getLightCoords", at = @At("RETURN"))
    private int addAmbientLight(int coords) {
        return VulkanOnly.switchedOff() ? coords : MovingLights.addTo(AmbientLight.lightCoords(x, y, z, coords), x, y, z);
    }
}
