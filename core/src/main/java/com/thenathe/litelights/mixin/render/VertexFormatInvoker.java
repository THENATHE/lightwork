package com.thenathe.litelights.mixin.render;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For PipelineRecipe: the builder can't place an attribute that spans several columns again. */
@Mixin(VertexFormat.class)
public interface VertexFormatInvoker {
    @Invoker("<init>")
    static VertexFormat litelights$create(List<VertexFormatElement> elements, int vertexSize, int stepRate) {
        throw new AssertionError();
    }
}
