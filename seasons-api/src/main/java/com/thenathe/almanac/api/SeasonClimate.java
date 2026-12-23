package com.thenathe.almanac.api;

import net.minecraft.core.BlockPos;

/** A biome's climate in the current season. Only what Lightwork asks of it. */
public final class SeasonClimate {
    private SeasonClimate() {
    }

    public Climate base() {
        throw AlmanacApi.onlyCompiledAgainst();
    }

    public boolean canFall() {
        throw AlmanacApi.onlyCompiledAgainst();
    }

    public float temperature() {
        throw AlmanacApi.onlyCompiledAgainst();
    }

    public boolean noSeasonalSnow() {
        throw AlmanacApi.onlyCompiledAgainst();
    }

    public boolean coldEnoughToSnow(BlockPos pos, int seaLevel) {
        throw AlmanacApi.onlyCompiledAgainst();
    }
}
