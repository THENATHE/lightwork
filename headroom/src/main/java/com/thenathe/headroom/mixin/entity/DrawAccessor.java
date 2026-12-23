package com.thenathe.headroom.mixin.entity;

import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StagedVertexBuffer.Draw.class)
public interface DrawAccessor {
    @Accessor("vertexCount")
    int headroom$vertexCount();
}
