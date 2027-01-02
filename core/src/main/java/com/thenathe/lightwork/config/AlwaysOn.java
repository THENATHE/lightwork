package com.thenathe.lightwork.config;

import com.thenathe.lightwork.engine.core.SystemLists;
import java.util.Set;

/**
 * What had a row until 2.2.0 and has none any more, and what never got one: it is on for everybody, or goes by the row that took it in. A value the
 * settings file has for one stays there, unread.
 *
 * <p>Each can still be turned off for a start, by the id its row had, to find the one behind a fault or to do without it:
 * {@code -Dlightwork.off=weather.glass_dust,general.shader_loop_caps}. The engine module's have {@code -Dlightwork.engine.off}.
 */
public enum AlwaysOn {
    /** render.pipeline.ShaderLoopCaps */
    SHADER_LOOP_CAPS("general.shader_loop_caps"),
    /** Part of World colours, as are the foliage's, whose id that row has. */
    MODDED_BIOME_FOG("general.modded_biome_fog"),
    NATURAL_FOLIAGE("general.natural_foliage"),
    /** Both are what Weather on glass draws. */
    GLASS_FROST("weather.glass_frost"),
    GLASS_DUST("weather.glass_dust"),
    /** render.feature.particles.DropGroups */
    GROUPED_DROPS("weather.grouped_drops"),
    /** Cloud density is that of the whole sky, not of each level. */
    SHARED_CLOUD_DENSITY("sky.cloud_density_shared"),
    /** Never had a row: Layered Clouds 1.9.0's puffed shapes, in place of the rounded ones the clouds had until 2.2.0. */
    PUFFED_CLOUDS("sky.cloud_puffs");

    public static final String OFF_PROPERTY = "lightwork.off";

    private final String id;
    private volatile boolean on;

    AlwaysOn(String id) {
        this.id = id;
        this.on = !SystemLists.names(Property.ENTRIES, id);
    }

    public String id() {
        return id;
    }

    public boolean isOn() {
        return on;
    }

    /** QA only: for comparing both in one run. Settings that are read from a snapshot need a new one. */
    public void setForQa(boolean isOn) {
        on = isOn;
    }

    /** An enum's constants are made before its own static fields. */
    private static final class Property {
        private static final Set<String> ENTRIES = SystemLists.read(OFF_PROPERTY);
    }
}
