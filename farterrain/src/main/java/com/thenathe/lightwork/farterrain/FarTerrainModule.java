package com.thenathe.lightwork.farterrain;

import com.thenathe.lightwork.api.LightworkModule;

/** The far terrain module's entrypoint ({@code lightwork:module} in fabric.mod.json). */
public final class FarTerrainModule implements LightworkModule {
    @Override
    public void initialize() {
        FarTerrain.register();
    }
}
