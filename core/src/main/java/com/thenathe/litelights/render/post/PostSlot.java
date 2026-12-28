package com.thenathe.litelights.render.post;

/**
 * Where a pass runs in the post chain. Slots run in the order listed. The world slots run as soon
 * as the level is finished, before the hand is drawn, and see the level's own depth; the final
 * slots run after the hand and the screen overlays, just before the HUD.
 *
 * <p>Light-post owns {@link #BLOOM}, {@link #LIGHT_RAYS}, {@link #ANTI_ALIASING}, {@link #HEAT_SHIMMER}
 * and {@link #TONEMAP}; water owns {@link #UNDERWATER}; particles-weather owns {@link #MIST_FIELD}. Water's reflections are traced in its own
 * surface shader, not in the chain. A new slot goes where its pass must run; see
 * docs/ARCHITECTURE.md.
 */
public enum PostSlot {
    /**
     * Grid rays' soft shadows (render.gridrays.ShadowMaskPass): reads the level's depth as it was drawn and changes
     * nothing on screen, so it comes before everything that does.
     */
    SHADOW_MASK(Stage.WORLD, "shadow rays"),
    /** Passes that only run while the camera is under water: the depth blur (water stream). */
    UNDERWATER(Stage.WORLD, "under water"),
    /** Particles-weather: the Mist field, before bloom so it covers what glows behind it. */
    MIST_FIELD(Stage.WORLD, "mist"),
    /** Light-post: reads bright and emissive pixels into the quarter-resolution bloom chain. */
    BLOOM(Stage.WORLD, "bloom"),
    /** Light-post: sunbeam slices, added to the level. */
    LIGHT_RAYS(Stage.WORLD, "sunbeams"),
    /** Light-post: FXAA or TAA. The last world pass, so it smooths everything above. */
    ANTI_ALIASING(Stage.WORLD, "anti-aliasing"),
    /**
     * The world's picture from its render size up to the window's (render.feature.upscale), when the
     * world is drawn smaller than the window. Everything before it runs at the render size; the heat
     * shimmer after it, the hand and the final stage at the window's.
     */
    UPSCALE(Stage.WORLD, "upscaling"),
    /**
     * Light-post: the heat shimmer (shimmer099). After anti-aliasing, so TAA's history never holds
     * the wavering picture (it would smear it, and the shimmer would ghost); after the Mist field and
     * the sunbeams, so the air above lava wavers whatever is seen through it, mist and beams too;
     * and in the world stage, before the hand and the HUD are drawn, so neither ever wavers.
     */
    HEAT_SHIMMER(Stage.WORLD, "heat shimmer"),
    /** Light-post: bloom composite, tonemap and colour grade, over the level and the hand. */
    TONEMAP(Stage.FINAL, "tonemap");

    public enum Stage { WORLD, FINAL }

    private final Stage stage;
    private final String workName;

    PostSlot(Stage stage, String workName) {
        this.stage = stage;
        this.workName = workName;
    }

    /** As the game's profiler chart names it. */
    public String workName() {
        return workName;
    }

    public Stage stage() {
        return stage;
    }
}
