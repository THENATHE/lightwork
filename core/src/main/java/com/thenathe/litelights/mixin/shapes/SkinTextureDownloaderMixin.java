package com.thenathe.litelights.mixin.shapes;

import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.shapes.TexelMasks;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A skin is only in main memory until it was copied to the graphics card. */
@Mixin(SkinTextureDownloader.class)
abstract class SkinTextureDownloaderMixin {
    @Inject(method = "registerTextureInManager", at = @At("HEAD"))
    private void litelights$rememberShape(ClientAsset.Texture texture, NativeImage contents, CallbackInfoReturnable<CompletableFuture<ClientAsset.Texture>> callback) {
        if (!VulkanOnly.switchedOff()) {
            TexelMasks.put(texture.texturePath(), contents);
        }
    }
}
