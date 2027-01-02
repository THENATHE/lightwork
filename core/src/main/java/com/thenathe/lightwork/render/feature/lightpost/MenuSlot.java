package com.thenathe.lightwork.render.feature.lightpost;

import org.jspecify.annotations.Nullable;

/** An item at its place in the GUI ({@code GuiItemRenderState}), which remembers the layer it is in. */
public interface MenuSlot {
    @Nullable MenuLayer lightwork$layer();

    void lightwork$setLayer(MenuLayer layer);
}
