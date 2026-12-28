package com.thenathe.litelights.render.feature.lightpost;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import org.jspecify.annotations.Nullable;

/**
 * A layer of the game's GUI ({@code GuiRenderState.Node}). What overlaps goes into layers above each other; what is in the
 * same layer doesn't touch, except for the glow of {@link MenuOutlines}, which reaches out of its item's slot.
 */
public interface MenuLayer {
    @Nullable MenuLayer litelights$below();

    boolean litelights$hasItems();

    /** Whether something other than plain rectangles and sprites is here at this place: another item, text, or a picture of a mob. */
    boolean litelights$hasPictureAt(ScreenRectangle place);

    /** Has a glow drawn in this layer. */
    void litelights$addGlow(BlitRenderState glow);

    /** Puts the glows over the layer's rectangles and sprites and under its items, once the game has sorted the layer. */
    void litelights$arrangeGlows();

    /**
     * The layer that draws an item's glow. Items side by side are mostly in one layer and the glow goes under all of them. The
     * item in a highlighted slot is one layer up, because of the highlight, but its glow belongs under its neighbours too.
     */
    default MenuLayer litelights$layerForGlow(ScreenRectangle place) {
        MenuLayer below = litelights$below();
        return below != null && below.litelights$hasItems() && !below.litelights$hasPictureAt(place) ? below : this;
    }
}
