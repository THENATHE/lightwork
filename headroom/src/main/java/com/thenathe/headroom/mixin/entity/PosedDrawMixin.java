package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.MobInstancing;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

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

    @Unique
    private boolean headroom$isRoom;

    @Override
    public int headroom$vertices() {
        return vertexCount;
    }

    @Override
    public void headroom$addVertices(int count, int bytes, int indices) {
        headroom$isRoom = true;
        vertexCount += count;
        vertexBufferSize += bytes;
        indexCount += indices;
    }

    @Override
    public int headroom$byteOffset() {
        return vertexOffset;
    }

    @Override
    public int headroom$bytes() {
        return vertexBufferSize;
    }

    @Override
    public boolean headroom$isRoom() {
        return headroom$isRoom;
    }

    @Override
    public void headroom$empty() {
        vertexCount = 0;
        indexCount = 0;
    }
}
