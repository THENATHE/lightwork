package com.thenathe.lightwork.mixin.lightpost;

import com.thenathe.lightwork.render.feature.lightpost.MenuLayer;
import com.thenathe.lightwork.render.feature.lightpost.MenuSlot;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiItemRenderState.class)
abstract class GuiItemRenderStateMixin implements MenuSlot {
    @Unique
    private @Nullable MenuLayer lightwork$layer;

    @Override
    public @Nullable MenuLayer lightwork$layer() {
        return lightwork$layer;
    }

    @Override
    public void lightwork$setLayer(MenuLayer layer) {
        lightwork$layer = layer;
    }
}
