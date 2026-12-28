package com.thenathe.litelights.mixin.lightpost;

import com.thenathe.litelights.render.feature.lightpost.MenuLayer;
import com.thenathe.litelights.render.feature.lightpost.MenuSlot;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiItemRenderState.class)
abstract class GuiItemRenderStateMixin implements MenuSlot {
    @Unique
    private @Nullable MenuLayer litelights$layer;

    @Override
    public @Nullable MenuLayer litelights$layer() {
        return litelights$layer;
    }

    @Override
    public void litelights$setLayer(MenuLayer layer) {
        litelights$layer = layer;
    }
}
