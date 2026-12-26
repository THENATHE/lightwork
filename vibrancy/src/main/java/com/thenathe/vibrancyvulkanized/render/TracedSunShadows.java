package com.thenathe.vibrancyvulkanized.render;

import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.litelights.api.SunShadows;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import net.minecraft.client.Minecraft;
import net.typho.vibrancy.SkyLight;
import net.typho.vibrancy.Vibrancy;
import org.jspecify.annotations.Nullable;

/** The same light as {@link WorldSunShadows}, with rays that find out where it gets. */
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
    public @Nullable AddedLight addedLight(Placement placement) {
        AddedLight light = WorldSunShadows.lightOf(placement);
        long record = light == null ? 0L : RayTracing.placeSun(placement.reach());
        if (record == 0L) {
            return light;
        }
        return light.withRays(new Rays(record, Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView(),
                SkyLight.directionAt(SkyLight.getLightAngle())));
    }

    @Override
    public boolean replacesMaps() {
        return RayTracing.replacesMaps();
    }

    @Override
    public void failed(Throwable problem) {
        RayTracing.failSun(problem);
    }

    /** The scene belongs to {@link RayTracing}, and the maps that colour the light to sky light. */
    @Override
    public void close() {
    }
}
