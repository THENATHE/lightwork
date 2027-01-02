package com.thenathe.litelights.farterrain.api;

/** @deprecated use {@link com.thenathe.lightwork.farterrain.api.FarTerrainPlugin} */
@Deprecated
public interface FarTerrainPlugin {
    String ENTRYPOINT = "litelights:farterrain";

    void registerFarTerrain(FarTerrainRegistrar registrar);

    /** The plugin as one of today's. */
    static com.thenathe.lightwork.farterrain.api.FarTerrainPlugin of(FarTerrainPlugin plugin) {
        return registrar -> plugin.registerFarTerrain(new FarTerrainRegistrar() {
            @Override
            public void blockRewrite(BlockRewrite rewrite) {
                registrar.blockRewrite(rewrite);
            }

            @Override
            public void predictionProvider(PredictionProvider provider) {
                registrar.predictionProvider(square -> provider.addTo(PredictedSquare.of(square)));
            }
        });
    }
}
