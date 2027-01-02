package com.thenathe.lightwork.engine.mixin.client;

import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.thenathe.lightwork.engine.client.IdleTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VulkanGpuTextureView.class)
abstract class TextureViewMixin implements IdleTextures.View {
    @Unique private long lightwork$lastUse = IdleTextures.now();

    @Inject(method = "vkImageView", at = @At("HEAD"))
    private void lightwork$noteUse(CallbackInfoReturnable<Long> callback) {
        lightwork$lastUse = IdleTextures.now();
    }

    @Override
    public long lightwork$lastUse() {
        return lightwork$lastUse;
    }
}
