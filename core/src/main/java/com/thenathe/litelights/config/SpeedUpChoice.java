package com.thenathe.litelights.config;

import com.thenathe.litelights.config.LiteLightsOptions.Automatic;
import net.fabricmc.loader.api.FabricLoader;

/** Whether the speed-ups that other mods have too run here: Automatic leaves them to such a mod, and the row names it. */
public final class SpeedUpChoice {
    private static final boolean LITHIUM = FabricLoader.getInstance().isModLoaded("lithium");
    private static final boolean BAD_OPTIMIZATIONS = FabricLoader.getInstance().isModLoaded("badoptimizations");

    private SpeedUpChoice() {
    }

    /** Called once, as the client starts. */
    static void showHandlers() {
        LiteLightsOptions.AMBIENT_PARTICLE_CACHE.feature().stateFrom(
            () -> state(LiteLightsOptions.AMBIENT_PARTICLE_CACHE.get(), LITHIUM, "Lithium"));
        LiteLightsOptions.RENDERER_LOOKUP.feature().stateFrom(
            () -> state(LiteLightsOptions.RENDERER_LOOKUP.get(), BAD_OPTIMIZATIONS, "BadOptimizations"));
    }

    public static boolean cachesAmbientParticles() {
        return runs(LiteLightsOptions.AMBIENT_PARTICLE_CACHE.get(), LITHIUM);
    }

    public static boolean remembersRenderers() {
        return runs(LiteLightsOptions.RENDERER_LOOKUP.get(), BAD_OPTIMIZATIONS);
    }

    static boolean runs(Automatic choice, boolean anotherModDoes) {
        return choice == Automatic.ON || choice == Automatic.AUTOMATIC && !anotherModDoes;
    }

    static RowState state(Automatic choice, boolean anotherModDoes, String modName) {
        return choice == Automatic.AUTOMATIC && anotherModDoes ? new RowState.HandledBy(modName) : RowState.READY;
    }
}
