package com.thenathe.litelights.farterrain.api;

import com.thenathe.lightwork.farterrain.api.LightworkFarTerrain;

/** @deprecated use {@link LightworkFarTerrain} */
@Deprecated
public final class LiteLightsFarTerrain {
    private static final FarTerrainApi API = new FarTerrainApi() {
        @Override
        public boolean drawn() {
            return LightworkFarTerrain.api().drawn();
        }

        @Override
        public float distance() {
            return LightworkFarTerrain.api().distance();
        }

        @Override
        public int highestLand(int minX, int minZ, int maxX, int maxZ) {
            return LightworkFarTerrain.api().highestLand(minX, minZ, maxX, maxZ);
        }

        @Override
        public void invalidate(int minX, int minZ, int maxX, int maxZ) {
            LightworkFarTerrain.api().invalidate(minX, minZ, maxX, maxZ);
        }
    };

    private LiteLightsFarTerrain() {
    }

    public static FarTerrainApi api() {
        return API;
    }
}
