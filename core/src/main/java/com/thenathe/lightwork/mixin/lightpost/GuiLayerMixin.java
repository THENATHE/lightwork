package com.thenathe.lightwork.mixin.lightpost;

import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.feature.lightpost.MenuLayer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The enchantment outline's glows have a place of their own within a layer of the GUI. A layer is only touched when one of its
 * items has a glow.
 */
@Mixin(targets = "net.minecraft.client.renderer.state.gui.GuiRenderState$Node")
abstract class GuiLayerMixin implements MenuLayer {
    @Shadow
    public @Nullable List<GuiElementRenderState> elementStates;
    @Shadow
    public @Nullable List<GuiItemRenderState> itemStates;
    @Shadow
    public @Nullable List<GuiTextRenderState> textStates;
    @Shadow
    public @Nullable List<PictureInPictureRenderState> picturesInPictureStates;

    @Unique
    private @Nullable MenuLayer lightwork$below;
    @Unique
    private @Nullable List<BlitRenderState> lightwork$glows;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void lightwork$rememberBelow(@Coerce @Nullable Object parent, CallbackInfo callback) {
        lightwork$below = (MenuLayer) parent;
    }

    @Inject(method = "addItem", at = @At("HEAD"))
    private void lightwork$noteItem(GuiItemRenderState itemState, CallbackInfo callback) {
        LightPost.get().menuOutlines().itemAdded(itemState, this);
    }

    @Override
    public @Nullable MenuLayer lightwork$below() {
        return lightwork$below;
    }

    @Override
    public boolean lightwork$hasItems() {
        return itemStates != null;
    }

    @Override
    public boolean lightwork$hasPictureAt(ScreenRectangle place) {
        return lightwork$reaches(itemStates, place) || lightwork$reaches(textStates, place) || lightwork$reaches(picturesInPictureStates, place);
    }

    @Unique
    private static boolean lightwork$reaches(@Nullable List<? extends ScreenArea> elements, ScreenRectangle place) {
        if (elements != null) {
            for (ScreenArea element : elements) {
                ScreenRectangle bounds = element.bounds();
                if (bounds != null && bounds.intersects(place)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void lightwork$addGlow(BlitRenderState glow) {
        if (lightwork$glows == null) {
            lightwork$glows = new ArrayList<>();
        }
        lightwork$glows.add(glow);
    }

    @Override
    public void lightwork$arrangeGlows() {
        if (elementStates == null || lightwork$glows == null) {
            return;
        }
        List<GuiElementRenderState> arranged = new ArrayList<>(elementStates.size() + lightwork$glows.size());
        List<GuiElementRenderState> pictures = new ArrayList<>();
        for (GuiElementRenderState element : elementStates) {
            // The game leaves the bounds out only of the pictures of items and mobs, which it adds once the layers are settled.
            (element.bounds() != null ? arranged : pictures).add(element);
        }
        arranged.addAll(lightwork$glows);
        arranged.addAll(pictures);
        elementStates = arranged;
        lightwork$glows = null;
    }
}
