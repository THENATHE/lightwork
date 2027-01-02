package com.thenathe.lightwork.lighting.config;

import com.google.gson.JsonElement;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Describes one field of {@link com.thenathe.lightwork.lighting.LightingSettings}.
 *
 * <p>The id is the key it had in the lighting module's config file, which core still knows it by, and must never change. What the player
 * sees of it, and when it can be used, is up to its row in core's list of settings.
 */
public abstract sealed class Setting<T> permits BooleanSetting, NumberSetting, ChoiceSetting {
    private final String id;
    private final SettingCategory category;
    private final Supplier<T> getter;
    private final Consumer<T> setter;
    private final T defaultValue;

    private @Nullable T lowEndDefault;

    protected Setting(String id, SettingCategory category, Supplier<T> getter, Consumer<T> setter) {
        this.id = id;
        this.category = category;
        this.getter = getter;
        this.setter = setter;
        defaultValue = getter.get();
    }

    /** Replaces the default on slow devices. */
    public Setting<T> withLowEndDefault(T value) {
        lowEndDefault = value;
        return this;
    }

    public String getId() {
        return id;
    }

    public SettingCategory getCategory() {
        return category;
    }

    /** The value the field starts out with. */
    public T getDefault() {
        return defaultValue;
    }

    public @Nullable T getLowEndDefault() {
        return lowEndDefault;
    }

    public void set(T value) {
        setter.accept(value);
    }

    public T get() {
        return getter.get();
    }

    /** Returns null if {@code json} isn't a value for this setting. Numbers out of range are moved to its nearest end. */
    public abstract @Nullable T parse(JsonElement json);

    public abstract JsonElement toJson(T value);
}
