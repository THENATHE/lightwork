package com.thenathe.vibrancyvulkanized.config;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** A factor, which the player sees as a percentage. */
public final class FactorSetting extends NumberSetting<Float> {
    private static final float DEFAULT_STEP = 0.05f;

    public FactorSetting(String id, SettingCategory category, float min, float max, Supplier<Float> getter, Consumer<Float> setter) {
        this(id, category, min, max, DEFAULT_STEP, getter, setter);
    }

    public FactorSetting(String id, SettingCategory category, float min, float max, float step, Supplier<Float> getter, Consumer<Float> setter) {
        super(id, category, min, max, step, getter, setter);
    }

    // whole percents, so that steps don't add up rounding errors in the file
    @Override
    protected Float convert(double value) {
        return Math.round(value * 100) / 100f;
    }
}
