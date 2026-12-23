package com.thenathe.vibrancyvulkanized.config;

import java.util.function.Consumer;
import java.util.function.Supplier;

public final class IntSetting extends NumberSetting<Integer> {
    public IntSetting(String id, SettingCategory category, int min, int max, int step, Supplier<Integer> getter, Consumer<Integer> setter) {
        super(id, category, min, max, step, getter, setter);
    }

    @Override
    protected Integer convert(double value) {
        return (int) Math.round(value);
    }
}
