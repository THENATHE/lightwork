package com.thenathe.vibrancyvulkanized;

import java.util.List;
import java.util.Locale;

/**
 * The materials that players have a slider for. What each is like by itself says how deep the lines and shapes in its textures
 * are, as the colours of a texture alone can't: the gap between two boards is drawn as dark as a crack in rock, and is far
 * less of one.
 */
public enum SurfaceKind {
    /** Planed boards with fine gaps, and bark. */
    WOOD(0.3F, 0.55F, 0.6F, 0.0F),
    STONE(0.8F, 0.85F, 1.0F, 0.3F),
    /** The rock around what sticks out. */
    ORE(0.6F, 0.85F, 1.0F, 0.3F),
    BRICK(0.8F, 0.85F, 0.8F, 0.0F),
    /** Sheets, whose edges are bent rather than cut. */
    METAL(0.5F, 0.4F, 0.5F, 0.0F),
    SOFT(0.45F, 0.5F, 0.7F, 0.0F),
    PLANT(0.4F, 0.5F, 0.7F, 0.0F),
    OTHER(0.6F, 0.55F, 0.8F, 0.0F),
    /** Where a resource pack says itself what a surface is like. It has no slider, and nothing here changes what the pack says. */
    GIVEN(1.0F, 0.55F, 1.0F, 0.0F);

    public static final List<SurfaceKind> WITH_SLIDER = List.of(WOOD, STONE, ORE, BRICK, METAL, SOFT, PLANT, OTHER);

    /** How deep a line that goes all the way across is, however dark it is drawn, of the full depth. */
    public final float jointDepth;
    /** The same for the lowest parts of rounded shapes. */
    public final float shapeDepth;
    /** How much of what is drawn on a texel counts for its slope. */
    public final float grain;
    /** How much of the shapes there is at least, where a texture is so faint or so noisy that it could as well be flat. */
    public final float leastShape;

    SurfaceKind(float jointDepth, float shapeDepth, float grain, float leastShape) {
        this.jointDepth = jointDepth;
        this.shapeDepth = shapeDepth;
        this.grain = grain;
        this.leastShape = leastShape;
    }

    /** As it is in the ids of settings. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
