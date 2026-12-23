package com.thenathe.vibrancyvulkanized.render;

import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.litelights.api.SunShadows;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import net.minecraft.client.Minecraft;
import net.typho.vibrancy.SkyLight;
import net.typho.vibrancy.Vibrancy;
import org.jspecify.annotations.Nullable;

/** Shadows of the sun and moon from rays. The maps of {@link WorldSunShadows} are there as well, for what the rays don't reach. */
public final class TracedSunShadows implements SunShadows {
    @Override
    public ShadowMethod method() {
        return ShadowMethod.RAYS;
    }

    @Override
    public @Nullable String unavailableReason() {
        if (VulkanOnly.switchedOff()) {
            return "Vibrancy is switched off";
        }
        String reason = RayTracing.unavailableReason();
        return reason != null ? reason : RayTracing.getSunFailure();
    }

    @Override
    public @Nullable Placed place(Placement placement) {
        Placed maps = SkyLight.placeForWorld(placement);
        long record = maps == null ? 0L : RayTracing.placeSun();
        if (record == 0L) {
            return maps;
        }
        return maps.withRays(new Rays(record, Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView()));
    }

    @Override
    public void failed(Throwable problem) {
        RayTracing.failSun(problem);
    }

    /** The scene belongs to {@link RayTracing}, and the maps to sky light. */
    @Override
    public void close() {
    }
}
