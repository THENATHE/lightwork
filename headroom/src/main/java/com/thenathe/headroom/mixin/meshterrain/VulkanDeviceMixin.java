package com.thenathe.headroom.mixin.meshterrain;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.meshterrain.MeshTerrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanDevice.class)
abstract class VulkanDeviceMixin {
    /** The game empties its list of things to destroy as it closes the device, so what is put there now still goes in time. */
    @Inject(method = "close", at = @At("HEAD"))
    private void headroom$releaseMeshTerrain(CallbackInfo callback) {
        MeshTerrain.releaseAll();
    }
}
