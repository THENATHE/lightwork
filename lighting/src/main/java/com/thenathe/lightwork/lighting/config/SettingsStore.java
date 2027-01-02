package com.thenathe.lightwork.lighting.config;

import com.google.gson.JsonElement;
import com.thenathe.lightwork.api.LightSettings;
import com.thenathe.lightwork.api.LightSettings.SharedShadows;
import com.thenathe.lightwork.lighting.LightingSettings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Keeps {@link LightingSettings} at what the player set in the one list of settings of the whole mod. That list belongs to
 * core, which also saves it and reads the config file the lighting module had when it was a mod of its own.
 */
public final class SettingsStore {
    private final LightSettings source;
    private final List<Setting<?>> settings;

    public SettingsStore(LightSettings source, List<Setting<?>> settings) {
        this.source = source;
        this.settings = settings;
    }

    public List<Setting<?>> getSettings() {
        return settings;
    }

    /** Puts everything into effect, now and whenever something is changed. */
    public void follow() {
        source.reads(settings.stream().map(Setting::getId).toList());
        source.onChange(this::apply);
        apply();
    }

    /** Slow devices have other defaults. */
    public <T> T defaultOf(Setting<T> setting) {
        T value = parse(setting, source.defaultValue(setting.getId()));
        return value == null ? setting.getDefault() : value;
    }

    /** What is in effect. */
    public <T> T valueOf(Setting<T> setting) {
        T value = parse(setting, source.value(setting.getId()));
        return value == null ? defaultOf(setting) : value;
    }

    private static <T> @Nullable T parse(Setting<T> setting, @Nullable JsonElement json) {
        return json == null ? null : setting.parse(json);
    }

    private void apply() {
        settings.forEach(this::apply);

        SharedShadows shared = source.sharedShadows();
        LightingSettings.shadowDarkness = shared.shadowDarkness();
        LightingSettings.extraShadowDarkness = shared.extraDarkness();
        LightingSettings.skyLightShadowDistance = shared.sunReach();
        LightingSettings.skyLightColour = shared.sunlightColour();
        LightingSettings.entityShadowsInSkyLight = shared.mobsInSun();
        LightingSettings.entityShadowsInBlockLight = shared.mobsByTorches();
    }

    private <T> void apply(Setting<T> setting) {
        setting.set(valueOf(setting));
    }

    /** Changes settings and saves them, null goes back to the default. */
    public void update(Map<Setting<?>, @Nullable JsonElement> changes) {
        var byId = new LinkedHashMap<String, @Nullable JsonElement>();
        changes.forEach((setting, json) -> byId.put(setting.getId(), json));
        source.change(byId);
    }
}
