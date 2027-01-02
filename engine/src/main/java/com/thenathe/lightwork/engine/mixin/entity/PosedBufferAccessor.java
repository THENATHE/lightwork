package com.thenathe.lightwork.engine.mixin.entity;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StagedVertexBuffer.class)
public interface PosedBufferAccessor {
    @Accessor("currentVertexBuffer")
    @Nullable GpuBuffer lightwork$currentVertexBuffer();
}
