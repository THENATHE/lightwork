package com.thenathe.vibrancyvulkanized.dynamic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;

/** The {@link LightFloor} of every moving light, one row for each, with its layers next to each other. */
final class LightFloorAtlas implements AutoCloseable {
    private static final int WIDTH = LightFloor.SIZE * LightFloor.SIZE;

    private final GpuTexture texture;
    private final GpuTextureView view;
    private final ByteBuffer buffer = MemoryUtil.memAlloc(LightFloor.BYTES);
    private final byte[] bytes = new byte[LightFloor.BYTES];

    LightFloorAtlas(int rows) {
        texture = RenderSystem.getDevice().createTexture(
                "Light around moving lights",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                GpuFormat.RG8_UNORM,
                WIDTH,
                LightFloor.SIZE * rows,
                1,
                1
        );
        view = RenderSystem.getDevice().createTextureView(texture);
    }

    GpuTextureView view() {
        return view;
    }

    void upload(int row, LightFloor floor) {
        buffer.clear().put(floor.write(bytes)).flip();
        RenderSystem.getDevice().createCommandEncoder()
                .writeToTexture(texture, buffer, 0, 0, 0, row * LightFloor.SIZE, WIDTH, LightFloor.SIZE);
    }

    @Override
    public void close() {
        view.close();
        texture.close();
        MemoryUtil.memFree(buffer);
    }
}
