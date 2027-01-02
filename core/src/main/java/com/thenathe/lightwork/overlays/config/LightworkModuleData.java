package com.thenathe.lightwork.overlays.config;

import com.google.gson.JsonObject;
import com.thenathe.lightwork.config.LightworkConfig;

/** The overlays module's object in {@code config/lightwork.json}, through the shared Lightwork config. */
public final class LightworkModuleData implements OverlayConfigStore.ModuleData {
    @Override
    public boolean exists() {
        return LightworkConfig.hasModule(OverlayConfigStore.MODULE_ID);
    }

    @Override
    public JsonObject read() {
        return LightworkConfig.module(OverlayConfigStore.MODULE_ID);
    }

    @Override
    public void write(JsonObject data) {
        OverlayConfigStore.replaceContents(LightworkConfig.module(OverlayConfigStore.MODULE_ID), data);
        LightworkConfig.save();
    }

    @Override
    public JsonObject readBeside(String key) {
        return LightworkConfig.hasModule(key) ? LightworkConfig.module(key) : null;
    }

    /** Kept under {@code modules.<key>}, where nothing reads or replaces it. */
    @Override
    public void writeBeside(String key, JsonObject data) {
        OverlayConfigStore.replaceContents(LightworkConfig.module(key), data);
        LightworkConfig.save();
    }
}
