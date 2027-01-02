package com.thenathe.lightwork.mixin.render;

import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PipelineCache.class)
public interface PipelineCacheAccessor {
    @Accessor("pipelineBuilder")
    PipelineBuilder lightwork$builder();

    @Accessor("shaderSource")
    ShaderSource lightwork$shaders();

    @Accessor("cache")
    Map<PipelineCache.Key, CompiledRenderPipeline> lightwork$compiled();
}
