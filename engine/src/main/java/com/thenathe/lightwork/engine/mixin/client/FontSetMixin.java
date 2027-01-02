package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.TextCache;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontSet.class)
abstract class FontSetMixin {
    @Inject(method = {"resetTextures", "close"}, at = @At("HEAD"))
    private void lightwork$forgetText(CallbackInfo callback) {
        TextCache.clear();
    }
}
