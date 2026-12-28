package com.thenathe.litelights.mixin.lightpost;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.litelights.render.feature.lightpost.MenuItem;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.SpecialModelWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * For its shimmer the game draws the picture of an enchanted item again in every frame. One that shows its outline in the
 * shimmer's place keeps its picture like any other item. The first call is the one for the shimmer; a second is for a texture that
 * moves, which stays.
 */
@Mixin({CuboidItemModelWrapper.class, SpecialModelWrapper.class})
abstract class ItemShimmerMixin {
    @WrapOperation(method = "update", require = 0,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;setAnimated()V", ordinal = 0))
    private void litelights$keepPicture(ItemStackRenderState output, Operation<Void> original) {
        if (!((MenuItem) output).litelights$isWithoutShimmer()) {
            original.call(output);
        }
    }
}
