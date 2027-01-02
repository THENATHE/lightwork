package com.thenathe.lightwork.api;

import java.util.function.Supplier;

/** What core gives the modules, installed once through {@link LightworkApi#install}. */
public record CoreServices(FrameAccess frame, SettingsAccess settings, FeatureStates features, RenderPasses passes,
                           ClimateAccess climate, ModuleSettings rows, WorldAccess world, NearTerrain nearTerrain,
                           Supplier<LightSettings> light) {
}
