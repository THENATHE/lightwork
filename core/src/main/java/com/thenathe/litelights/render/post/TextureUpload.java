package com.thenathe.litelights.render.post;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.nio.ByteBuffer;

/**
 * Uploads for textures with large texels. Vulkan wants the texels to start at a multiple of their
 * size in the buffer they are copied from, and the game's own {@code writeToTexture} puts them right
 * behind the upload before, wherever that ended.
 */
public final class TextureUpload {
    private TextureUpload() {
    }

    /** Fills the whole texture. */
    public static void fill(GpuTexture texture, ByteBuffer texels) {
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBufferSlice staged = encoder.transientMemory().uploadStaging(texels, texture.getFormat().blockSize(), GpuBuffer.USAGE_COPY_SRC);
        int width = texture.getWidth(0);
        int height = texture.getHeight(0);
        encoder.copyBufferToTexture(staged, 0, 0, width, height, texture, 0, 0, width, height, 0, 0);
    }
}
