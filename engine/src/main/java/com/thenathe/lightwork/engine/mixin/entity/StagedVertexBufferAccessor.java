package com.thenathe.lightwork.engine.mixin.entity;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StagedVertexBuffer.class)
public interface StagedVertexBufferAccessor {
    @Accessor("lastBuildingDraw")
    StagedVertexBuffer.@Nullable Draw lightwork$lastBuildingDraw();

    @Accessor("lastVertexBuilder")
    @Nullable BufferBuilder lightwork$lastVertexBuilder();
}
