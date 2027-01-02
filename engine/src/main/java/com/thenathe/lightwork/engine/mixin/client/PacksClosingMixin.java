package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.LateModels;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ReloadableResourceManager.class)
abstract class PacksClosingMixin {
    @Inject(method = "createReload", at = @At("HEAD"))
    private void lightwork$letModelsFinish(CallbackInfoReturnable<ReloadInstance> callback) {
        LateModels.waitAndForget();
    }
}
