package com.thenathe.lightwork.engine.culling;

/** How many mobs are drawn in one place. The numbers are distances in blocks and how many are left from there on. */
public enum DensityMode {
    OFF(""),
    LOW("16:6, 32:2, 64:1"),
    HIGH("16:8, 32:4, 64:2"),
    /** The player's own steps, {@link CullingRows#TIERS}. */
    CUSTOM("");

    private final String tiers;

    DensityMode(String tiers) {
        this.tiers = tiers;
    }

    DensityTiers tiers(String custom) {
        return DensityTiers.parse(this == CUSTOM ? custom : tiers);
    }
}
