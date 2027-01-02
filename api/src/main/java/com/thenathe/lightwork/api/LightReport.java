package com.thenathe.lightwork.api;

import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * What the lighting module's renderer did for light and shadows in the last frame, for the debug screen. None of it is what the settings
 * ask for: core knows those, and says so where the two differ. Only put together while somebody looks at it.
 *
 * @param mobsInSunByRays whether rays have the shadows of all mobs in the sun or moon
 * @param ownSkyLight     whether light from the sky is drawn in passes of its own, with a shadow map of its own: an End flash,
 *                        or the sun where another mod's shader draws the terrain
 */
public record LightReport(Rays rays, Lamps lamps, MobsByLamps mobsByLamps, boolean mobsInSunByRays, HeldLights heldLights,
                          Bounce bounce, Surfaces surfaces, boolean ownSkyLight) {
    private static @Nullable Supplier<LightReport> source;

    public static void offer(Supplier<LightReport> offered) {
        source = offered;
    }

    /** Null without Sodium, which that renderer needs. On the render thread. */
    public static @Nullable LightReport current() {
        return source == null ? null : source.get();
    }

    public enum Scene {
        /** Nothing asks for rays, or something only just did. */
        NONE,
        UNAVAILABLE,
        FAILED,
        /** There, and still taking in the land around the camera. */
        BUILDING,
        COMPLETE,
        /** There with no land in it, as grid rays answer for every block and hardware rays only go to mobs. */
        MOBS_ONLY
    }

    /**
     * The scene that all rays go through.
     *
     * @param reachesSun whether rays to the sun or moon have anything to go through yet
     * @param sunReach   how far from the camera they are used, in blocks
     */
    public record Rays(Scene scene, boolean reachesSun, int sunReach, boolean sunFailed, boolean mobsFailed) {
        /** Whether anything can be ray traced now. */
        public boolean isThere() {
            return scene == Scene.BUILDING || scene == Scene.COMPLETE || scene == Scene.MOBS_ONLY;
        }
    }

    /**
     * @param byRays        whether the nearest lamps have their shadows from rays
     * @param lit           lamps on the screen that are drawn
     * @param traced        how many of those have rays now
     * @param mapped        how many of those have a shadow map now
     */
    public record Lamps(boolean castShadows, boolean byRays, int lit, int traced, int mapped, int raysPerShadow, boolean smoothEdges) {
    }

    /** @param mapped lamps that have a map of the mobs around them now */
    public record MobsByLamps(boolean castShadows, boolean byRays, int mapped, int distance) {
    }

    /** Who draws the light that players and mobs carry. */
    public enum HeldLightSource { NOBODY, LAMB_DYNAMIC_LIGHTS, LIGHTWORK }

    /**
     * @param heldBack whether Lightwork is to draw them and leaves it, as LambDynamicLights still does
     * @param casting  how many cast shadows now
     */
    public record HeldLights(HeldLightSource source, boolean heldBack, boolean castShadows, int casting) {
    }

    /** Why something that changes the terrain's shader isn't there. */
    public enum TerrainProblem { NONE, OTHER_SHADER, FAILED }

    /** @param rays for each block, or for each spot of a surface when they are {@code traced} */
    public record Bounce(boolean drawn, boolean traced, int rays, int bounces, TerrainProblem problem) {
    }

    /** @param edges whether deep relief goes on around the edges of blocks */
    public record Surfaces(boolean fullShine, boolean sideLight, boolean bumps, boolean deep, boolean edges) {
    }
}
