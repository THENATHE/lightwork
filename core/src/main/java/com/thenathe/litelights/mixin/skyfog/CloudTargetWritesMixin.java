package com.thenathe.litelights.mixin.skyfog;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.thenathe.litelights.render.feature.skyfog.GameCloudTarget;
import java.nio.ByteBuffer;
import java.util.List;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tells {@link GameCloudTarget} of everything that writes to a texture, the game's work and that of other mods. These are
 * all the ways there are, short of handing commands to Vulkan directly. They are required, as the target would be
 * taken for empty without them.
 */
@Mixin(VulkanCommandEncoder.class)
abstract class CloudTargetWritesMixin {
    @Inject(method = "createRenderPass", at = @At("HEAD"))
    private void litelights$passWrites(RenderPassDescriptor descriptor, CallbackInfoReturnable<RenderPassBackend> info) {
        List<RenderPassDescriptor.Attachment> attachments = descriptor.attachments();
        for (int i = 0; i < attachments.size(); i++) {
            GameCloudTarget.get().written(attachments.get(i).textureView().texture());
        }
    }

    @Inject(method = "clearColorTexture", at = @At("HEAD"))
    private void litelights$colourCleared(GpuTexture colorTexture, Vector4fc clearColor, CallbackInfo info) {
        GameCloudTarget.get().written(colorTexture);
    }

    @Inject(method = "clearDepthTexture", at = @At("HEAD"))
    private void litelights$depthCleared(GpuTexture depthTexture, double clearDepth, CallbackInfo info) {
        GameCloudTarget.get().written(depthTexture);
    }

    @Inject(method = "clearColorAndDepthTextures", at = @At("HEAD"))
    private void litelights$bothCleared(GpuTexture colorTexture, Vector4fc clearColor, GpuTexture depthTexture, double clearDepth, CallbackInfo info) {
        GameCloudTarget.get().written(colorTexture);
        GameCloudTarget.get().written(depthTexture);
    }

    @Inject(method = "writeToTexture", at = @At("HEAD"))
    private void litelights$uploaded(GpuTexture destination, ByteBuffer source, int mipLevel, int depthOrLayer, int destX, int destY, int width, int height,
                                     CallbackInfo info) {
        GameCloudTarget.get().written(destination);
    }

    @Inject(method = "copyBufferToTexture", at = @At("HEAD"))
    private void litelights$copiedFromBuffer(GpuBufferSlice source, int sourceX, int sourceY, int sourceWidth, int sourceHeight, GpuTexture destination,
                                             int destinationX, int destinationY, int copyWidth, int copyHeight, int mipLevel, int arrayLayer,
                                             CallbackInfo info) {
        GameCloudTarget.get().written(destination);
    }

    @Inject(method = "copyTextureToTexture", at = @At("HEAD"))
    private void litelights$copied(GpuTexture source, GpuTexture destination, int mipLevel, int destX, int destY, int sourceX, int sourceY, int width,
                                   int height, CallbackInfo info) {
        GameCloudTarget.get().written(destination);
    }
}
