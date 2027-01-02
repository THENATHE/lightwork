package com.thenathe.litelights.farterrain.api;

/** @deprecated use {@link com.thenathe.lightwork.farterrain.api.PredictionProvider} */
@Deprecated
@FunctionalInterface
public interface PredictionProvider {
    void addTo(PredictedSquare square);
}
