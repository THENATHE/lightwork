package com.thenathe.lightwork.mixin.farterrain;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.farterrain.seed.PredictionGuard;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The real world's saved data, never made or replaced by a feature placed on predicted land
 * (PredictionGuard); reading data that is already there is left alone.
 */
@Mixin(SavedDataStorage.class)
abstract class SavedDataStorageGuardMixin {
    @Inject(method = "computeIfAbsent", at = @At("HEAD"), require = 0)
    private void lightwork$refuseNewDataFromPredictedLand(CallbackInfoReturnable<?> callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("SavedDataStorage.computeIfAbsent");
    }

    @Inject(method = "set", at = @At("HEAD"), require = 0)
    private void lightwork$refuseDataFromPredictedLand(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("SavedDataStorage.set");
    }
}
