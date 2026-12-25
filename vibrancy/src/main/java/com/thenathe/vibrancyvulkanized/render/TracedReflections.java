package com.thenathe.vibrancyvulkanized.render;

import com.thenathe.litelights.api.ReflectionRays;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import org.jspecify.annotations.Nullable;

/** What reflections need for their rays, which go through the same scene as those for shadows. */
public final class TracedReflections implements ReflectionRays.Source {
    @Override
    public @Nullable String unavailableReason() {
        if (VulkanOnly.switchedOff() || !VibrancySettings.enabled) {
            return "Vibrancy is switched off";
        }
        String reason = RayTracing.unavailableReason();
        return reason != null ? reason : RayTracing.getFailure();
    }

    @Override
    public long prepare(float reach) {
        return RayTracing.placeReflections(reach);
    }

    @Override
    public void stop() {
        RayTracing.stopReflections();
    }
}
