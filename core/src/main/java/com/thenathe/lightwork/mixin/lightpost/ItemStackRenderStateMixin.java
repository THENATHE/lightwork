package com.thenathe.lightwork.mixin.lightpost;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.feature.lightpost.MenuItem;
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
    private int lightwork$glow;
    @Unique
    private boolean lightwork$withoutShimmer;

    @Override
    public int lightwork$glow() {
        return lightwork$glow;
    }

    @Override
    public boolean lightwork$isWithoutShimmer() {
        return lightwork$withoutShimmer;
    }

    @Override
    public void lightwork$outline(int colour, boolean withoutShimmer) {
        lightwork$glow = colour;
        lightwork$withoutShimmer = withoutShimmer;
    }

    @Override
    public boolean lightwork$hasMovingTexture() {
        for (int layer = 0; layer < activeLayerCount; layer++) {
            for (BakedQuad quad : ((LayerQuadsAccessor) layers[layer]).lightwork$quads().all()) {
                if ((quad.materialInfo().flags() & BakedQuad.FLAG_ANIMATED) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void lightwork$clearGlow(CallbackInfo callback) {
        lightwork$glow = 0;
        lightwork$withoutShimmer = false;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void lightwork$beginItem(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int overlayCoords, int outlineColor,
                                      CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightPost.get().markers().beginItem(displayContext, poseStack, lightwork$withoutShimmer);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void lightwork$endItem(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int overlayCoords, int outlineColor,
                                    CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightPost.get().markers().endItem();
    }
}
