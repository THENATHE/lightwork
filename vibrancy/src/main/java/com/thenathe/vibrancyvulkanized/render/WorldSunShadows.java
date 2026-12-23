package com.thenathe.vibrancyvulkanized.render;

import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.litelights.api.SunShadows;
import com.thenathe.litelights.api.VulkanOnly;
import net.typho.vibrancy.SkyLight;
import org.jspecify.annotations.Nullable;

/** What sky light offers the rest of the mod: its shadows of the sun and moon, for the lighting modes that draw its light. */
public final class WorldSunShadows implements SunShadows {
    @Override
    public ShadowMethod method() {
        return SkyLight.getShadows().method();
    }

    @Override
    public @Nullable String unavailableReason() {
        return VulkanOnly.switchedOff() ? "Vibrancy is switched off" : SkyLight.getShadows().unavailableReason();
    }

    @Override
    public @Nullable Placed place(Placement placement) {
        return SkyLight.placeForWorld(placement);
    }

    /** The maps belong to sky light, which closes them. */
    @Override
    public void close() {
    }
}
