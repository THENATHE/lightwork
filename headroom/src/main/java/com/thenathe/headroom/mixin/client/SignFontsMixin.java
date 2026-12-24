package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.TextCache;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same as {@link FontSetMixin}, for the outlines when only those are remembered. */
@Mixin(FontSet.class)
abstract class SignFontsMixin {
    @Inject(method = {"resetTextures", "close"}, at = @At("HEAD"))
    private void headroom$forgetOutlines(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            TextCache.clear();
        }
    }
}
