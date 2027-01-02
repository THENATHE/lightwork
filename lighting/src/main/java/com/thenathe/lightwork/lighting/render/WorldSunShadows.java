package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.api.ShadowMethod;
import com.thenathe.lightwork.api.SunShadows;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.SkyLight;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** The light that the sun and moon add in Realtime, where Lightwork's own map says what they reach. */
public final class WorldSunShadows implements SunShadows {
    @Override
    public ShadowMethod method() {
        return SkyLight.getShadows().method();
    }

    @Override
    public @Nullable String unavailableReason() {
        return VulkanOnly.switchedOff() ? "Lightwork lighting is switched off" : SkyLight.getShadows().unavailableReason();
    }

    @Override
    public @Nullable AddedLight addedLight(Placement placement) {
        return lightOf(placement);
    }

    static @Nullable AddedLight lightOf(Placement placement) {
        Vector3fc color = SkyLight.lightWithoutShadows(placement);
        return color == null ? null : new AddedLight(color, LightingSettings.skyLightOnEntities, LightingSettings.translucentLightEnabled, null);
    }

    /** The maps that colour the light belong to sky light, which closes them. */
    @Override
    public void close() {
    }
}
