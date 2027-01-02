package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.LateModels;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chunks are built on other threads, which can't wait for the models. */
@Mixin(Minecraft.class)
abstract class LevelModelsMixin {
    @Inject(method = "setLevel", at = @At("HEAD"))
    private void lightwork$waitForModels(CallbackInfo callback) {
        LateModels.need();
    }
}
