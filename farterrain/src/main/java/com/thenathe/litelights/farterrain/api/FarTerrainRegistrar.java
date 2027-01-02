package com.thenathe.litelights.farterrain.api;

/** @deprecated use {@link com.thenathe.lightwork.farterrain.api.FarTerrainRegistrar} */
@Deprecated
public interface FarTerrainRegistrar {
    void blockRewrite(BlockRewrite rewrite);

    void predictionProvider(PredictionProvider provider);
}
