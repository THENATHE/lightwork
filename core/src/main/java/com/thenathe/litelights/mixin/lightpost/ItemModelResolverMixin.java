package com.thenathe.litelights.mixin.lightpost;

import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.lightpost.LightPost;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The last place that knows the stack behind an item of the GUI, and one that other mods' screens come through as well. Only the GUI
 * draws from the kind of state that keeps track of what it was made of. An item in a frame or a hand never has one.
 */
@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
    @Inject(method = "updateForTopItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;appendItemLayers(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/ItemOwner;I)V"),
        require = 0)
    private void litelights$markMenuItem(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext, @Nullable Level level,
                                         @Nullable ItemOwner owner, int seed, CallbackInfo callback) {
        if (displayContext == ItemDisplayContext.GUI && output instanceof TrackingItemStackRenderState tracked && !VulkanOnly.switchedOff()) {
            LightPost.get().menuOutlines().mark(tracked, item);
        }
    }
}
