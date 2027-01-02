package com.thenathe.lightwork.mixin.farterrain;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.farterrain.seed.PredictionGuard;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No entity added to the real world by a feature placed on predicted land (PredictionGuard). */
@Mixin(ServerLevel.class)
abstract class ServerLevelGuardMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), require = 0)
    private void lightwork$refuseEntityFromPredictedLand(CallbackInfoReturnable<Boolean> callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("ServerLevel.addFreshEntity");
    }
}
