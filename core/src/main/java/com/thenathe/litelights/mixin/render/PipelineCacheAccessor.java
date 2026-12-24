package com.thenathe.litelights.mixin.render;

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
    PipelineBuilder litelights$builder();

    @Accessor("shaderSource")
    ShaderSource litelights$shaders();

    @Accessor("cache")
    Map<PipelineCache.Key, CompiledRenderPipeline> litelights$compiled();
}
