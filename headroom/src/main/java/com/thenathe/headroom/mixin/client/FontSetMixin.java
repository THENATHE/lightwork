package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.TextCache;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontSet.class)
abstract class FontSetMixin {
    @Inject(method = {"resetTextures", "close"}, at = @At("HEAD"))
    private void headroom$forgetText(CallbackInfo callback) {
        TextCache.clear();
    }
}
