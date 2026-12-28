package com.thenathe.litelights.render.feature.lightpost;

/** What {@link MenuOutlines} knows of an item that is about to be drawn, kept with the game's own state of it. */
public interface MenuItem {
    /** The colour it glows in as 0xAARRGGBB, or 0 for one without an outline. */
    int litelights$glow();

    /** Whether it is drawn without its shimmer, which its outline stands for. */
    boolean litelights$isWithoutShimmer();

    void litelights$outline(int colour, boolean withoutShimmer);

    /** Whether its textures move, so that its shape may be another one in the next frame. */
    boolean litelights$hasMovingTexture();
}
