package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.MobInstancing;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(StagedVertexBuffer.Draw.class)
abstract class PosedDrawMixin implements MobInstancing.OpenDraw {
    @Shadow
    private int vertexBufferSize;

    @Shadow
    private int vertexCount;

    @Shadow
    private int indexCount;

    @Shadow
    private int vertexOffset;

    @Override
    public int headroom$vertices() {
        return vertexCount;
    }

    @Override
    public void headroom$addVertices(int count, int bytes, int indices) {
        vertexCount += count;
        vertexBufferSize += bytes;
        indexCount += indices;
    }

    @Override
    public int headroom$byteOffset() {
        return vertexOffset;
    }

    @Override
    public void headroom$empty() {
        vertexCount = 0;
        indexCount = 0;
    }
}
