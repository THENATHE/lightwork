package com.thenathe.lightwork.render.feature.lightpost;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import org.jspecify.annotations.Nullable;

/**
 * A layer of the game's GUI ({@code GuiRenderState.Node}). What overlaps goes into layers above each other; what is in the
 * same layer doesn't touch, except for the glow of {@link MenuOutlines}, which reaches out of its item's slot.
 */
public interface MenuLayer {
    @Nullable MenuLayer lightwork$below();

    boolean lightwork$hasItems();

    /** Whether something other than plain rectangles and sprites is here at this place: another item, text, or a picture of a mob. */
    boolean lightwork$hasPictureAt(ScreenRectangle place);

    /** Has a glow drawn in this layer. */
    void lightwork$addGlow(BlitRenderState glow);

    /** Puts the glows over the layer's rectangles and sprites and under its items, once the game has sorted the layer. */
    void lightwork$arrangeGlows();

    /**
     * The layer that draws an item's glow. Items side by side are mostly in one layer and the glow goes under all of them. The
     * item in a highlighted slot is one layer up, because of the highlight, but its glow belongs under its neighbours too.
     */
    default MenuLayer lightwork$layerForGlow(ScreenRectangle place) {
        MenuLayer below = lightwork$below();
        return below != null && below.lightwork$hasItems() && !below.lightwork$hasPictureAt(place) ? below : this;
    }
}
