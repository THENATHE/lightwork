package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.TextCache;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same as {@link FontSetMixin}, for the outlines when only those are remembered. */
@Mixin(FontSet.class)
abstract class SignFontsMixin {
    @Inject(method = {"resetTextures", "close"}, at = @At("HEAD"))
    private void lightwork$forgetOutlines(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            TextCache.clear();
        }
    }
}
