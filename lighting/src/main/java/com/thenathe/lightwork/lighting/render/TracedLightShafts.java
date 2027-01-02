package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.api.LightShafts;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import net.minecraft.client.Minecraft;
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
                Minecraft.getInstance().getTextureManager().getTexture(Lighting.transmissionAtlasLocation).textureView());
    }
}
