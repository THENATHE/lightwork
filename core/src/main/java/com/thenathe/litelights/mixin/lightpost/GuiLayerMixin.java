package com.thenathe.litelights.mixin.lightpost;

import com.thenathe.litelights.render.feature.lightpost.LightPost;
import com.thenathe.litelights.render.feature.lightpost.MenuLayer;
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
    private @Nullable MenuLayer litelights$below;
    @Unique
    private @Nullable List<BlitRenderState> litelights$glows;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void litelights$rememberBelow(@Coerce @Nullable Object parent, CallbackInfo callback) {
        litelights$below = (MenuLayer) parent;
    }

    @Inject(method = "addItem", at = @At("HEAD"))
    private void litelights$noteItem(GuiItemRenderState itemState, CallbackInfo callback) {
        LightPost.get().menuOutlines().itemAdded(itemState, this);
    }

    @Override
    public @Nullable MenuLayer litelights$below() {
        return litelights$below;
    }

    @Override
    public boolean litelights$hasItems() {
        return itemStates != null;
    }

    @Override
    public boolean litelights$hasPictureAt(ScreenRectangle place) {
        return litelights$reaches(itemStates, place) || litelights$reaches(textStates, place) || litelights$reaches(picturesInPictureStates, place);
    }

    @Unique
    private static boolean litelights$reaches(@Nullable List<? extends ScreenArea> elements, ScreenRectangle place) {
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
    public void litelights$addGlow(BlitRenderState glow) {
        if (litelights$glows == null) {
            litelights$glows = new ArrayList<>();
        }
        litelights$glows.add(glow);
    }

    @Override
    public void litelights$arrangeGlows() {
        if (elementStates == null || litelights$glows == null) {
            return;
        }
        List<GuiElementRenderState> arranged = new ArrayList<>(elementStates.size() + litelights$glows.size());
        List<GuiElementRenderState> pictures = new ArrayList<>();
        for (GuiElementRenderState element : elementStates) {
            // The game leaves the bounds out only of the pictures of items and mobs, which it adds once the layers are settled.
            (element.bounds() != null ? arranged : pictures).add(element);
        }
        arranged.addAll(litelights$glows);
        arranged.addAll(pictures);
        elementStates = arranged;
        litelights$glows = null;
    }
}
