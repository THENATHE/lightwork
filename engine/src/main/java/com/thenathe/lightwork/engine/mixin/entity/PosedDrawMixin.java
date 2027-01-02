package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.engine.entity.MobInstancing;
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
    private boolean lightwork$isRoom;

    @Override
    public int lightwork$vertices() {
        return vertexCount;
    }

    @Override
    public void lightwork$addVertices(int count, int bytes, int indices) {
        lightwork$isRoom = true;
        vertexCount += count;
        vertexBufferSize += bytes;
        indexCount += indices;
    }

    @Override
    public int lightwork$byteOffset() {
        return vertexOffset;
    }

    @Override
    public int lightwork$bytes() {
        return vertexBufferSize;
    }

    @Override
    public boolean lightwork$isRoom() {
        return lightwork$isRoom;
    }

    @Override
    public void lightwork$empty() {
        vertexCount = 0;
        indexCount = 0;
    }
}
