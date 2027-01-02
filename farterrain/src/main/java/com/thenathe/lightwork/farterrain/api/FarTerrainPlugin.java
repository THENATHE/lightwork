package com.thenathe.lightwork.farterrain.api;

/**
 * A mod's hook into Lightwork's far terrain, found through the Fabric entrypoint
 * {@code "lightwork:farterrain"} in the mod's {@code fabric.mod.json} (client side), so the mod
 * needs no hard dependency on Lightwork: without it the entrypoint is never called. Called once,
 * as far terrain starts.
 */
public interface FarTerrainPlugin {
    /** The entrypoint's key. */
    String ENTRYPOINT = "lightwork:farterrain";

    void registerFarTerrain(FarTerrainRegistrar registrar);
}
