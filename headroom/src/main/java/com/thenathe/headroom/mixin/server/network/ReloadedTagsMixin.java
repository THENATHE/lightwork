package com.thenathe.headroom.mixin.server.network;

import com.thenathe.headroom.network.JoinPackets;
import net.minecraft.server.ReloadableServerResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReloadableServerResources.class)
abstract class ReloadedTagsMixin {
    @Inject(method = "updateComponentsAndStaticRegistryTags", at = @At("RETURN"))
    private void headroom$forgetRegistries(CallbackInfo callback) {
        JoinPackets.REGISTRIES.forget();
    }
}
