package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.api.ReflectionRays;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import org.jspecify.annotations.Nullable;

/** What reflections need for their rays, which go through the same scene as those for shadows. */
public final class TracedReflections implements ReflectionRays.Source {
    @Override
    public @Nullable String unavailableReason() {
        if (VulkanOnly.switchedOff() || !LightingSettings.enabled) {
            return "Lightwork lighting is switched off";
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
