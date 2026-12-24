package com.thenathe.headroom.mixin.client;

import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.thenathe.headroom.client.IdleTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VulkanGpuTextureView.class)
abstract class TextureViewMixin implements IdleTextures.View {
    @Unique private long headroom$lastUse = IdleTextures.now();

    @Inject(method = "vkImageView", at = @At("HEAD"))
    private void headroom$noteUse(CallbackInfoReturnable<Long> callback) {
        headroom$lastUse = IdleTextures.now();
    }

    @Override
    public long headroom$lastUse() {
        return headroom$lastUse;
    }
}
