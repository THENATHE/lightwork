package com.thenathe.litelights.mixin.lightpost;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.lightpost.LightPost;
import com.thenathe.litelights.render.feature.lightpost.MenuItem;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the enchantment outline's markers which item stack is being submitted, and in which
 * context (a hand, the ground, a frame), while its layers submit themselves. Also keeps what the
 * outline in the hotbar and on screens has to know of an item (MenuOutlines).
 */
@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements MenuItem {
    @Shadow
    ItemDisplayContext displayContext;
    @Shadow
    private int activeLayerCount;
    @Shadow
    private ItemStackRenderState.LayerRenderState[] layers;
    @Unique
    private int litelights$glow;
    @Unique
    private boolean litelights$withoutShimmer;

    @Override
    public int litelights$glow() {
        return litelights$glow;
    }

    @Override
    public boolean litelights$isWithoutShimmer() {
        return litelights$withoutShimmer;
    }

    @Override
    public void litelights$outline(int colour, boolean withoutShimmer) {
        litelights$glow = colour;
        litelights$withoutShimmer = withoutShimmer;
    }

    @Override
    public boolean litelights$hasMovingTexture() {
        for (int layer = 0; layer < activeLayerCount; layer++) {
            for (BakedQuad quad : ((LayerQuadsAccessor) layers[layer]).litelights$quads().all()) {
                if ((quad.materialInfo().flags() & BakedQuad.FLAG_ANIMATED) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void litelights$clearGlow(CallbackInfo callback) {
        litelights$glow = 0;
        litelights$withoutShimmer = false;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void litelights$beginItem(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int overlayCoords, int outlineColor,
                                      CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightPost.get().markers().beginItem(displayContext, poseStack, litelights$withoutShimmer);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void litelights$endItem(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int overlayCoords, int outlineColor,
                                    CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightPost.get().markers().endItem();
    }
}
