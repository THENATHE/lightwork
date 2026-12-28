package com.thenathe.vibrancyvulkanized.render;

import com.thenathe.litelights.api.LightShafts;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import net.minecraft.client.Minecraft;
import net.typho.vibrancy.Vibrancy;
import org.jspecify.annotations.Nullable;

/** What the sunbeams and lamp shafts need for their rays, which go through the same scene as those for shadows. */
public final class TracedLightShafts implements LightShafts.Source {
    @Override
    public void prepare(boolean sun, boolean lamps) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        if (sun) {
            RayTracing.placeSunForShafts();
        }
        if (lamps) {
            RayTracing.placeShaftLamps();
        }
    }

    @Override
    public LightShafts.@Nullable Rays rays() {
        if (VulkanOnly.switchedOff() || !RayTracing.isActive() || RayTracing.getSunFailure() != null) {
            return null;
        }
        return new LightShafts.Rays(RayTracing.sunAddress(), RayTracing.shaftLampsAddress(),
                Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView());
    }
}
