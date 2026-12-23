package com.thenathe.headroom.meshterrain;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.headroom.mixin.meshterrain.GlslCompilerAccessor;
import com.thenathe.headroom.vulkan.ShaderCompiler;
import org.jspecify.annotations.Nullable;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.util.shaderc.ShadercIncludeResolve;

/**
 * Keeps the source of terrain vertex shaders on its way from where the game compiles it to where the pipeline is made. Both
 * happen one after the other on the same thread, but the second only knows the compiled shader.
 */
public final class TerrainShaders {
    private static final ThreadLocal<@Nullable TerrainPipeline> COMPILING = new ThreadLocal<>();

    private TerrainShaders() {
    }

    /** After the shaders of a pipeline were compiled, and before they are used. */
    static void keep(RenderPipeline pipeline, ShaderSource sources, GlslCompiler compiler, DeviceInfo device, CreateInfo info) {
        COMPILING.remove();
        if (!TerrainPipeline.hasTerrainVertices(pipeline)) {
            return;
        }
        String source = sources.getShader(pipeline.getShaders().get(ShaderType.VERTEX), ShaderType.VERTEX);
        if (source != null) {
            COMPILING.set(TerrainPipeline.of(info, preprocess(pipeline, source, sources, (GlslCompilerAccessor) compiler, device)));
        }
    }

    /** What was kept for the pipeline that is being made on this thread. */
    static @Nullable TerrainPipeline find(CreateInfo info) {
        TerrainPipeline kept = COMPILING.get();
        return kept != null && kept.info() == info ? kept : null;
    }

    static void forget() {
        COMPILING.remove();
    }

    /** With the very options the game compiled it with. */
    private static String preprocess(RenderPipeline pipeline, String source, ShaderSource sources, GlslCompilerAccessor compiler, DeviceInfo device) {
        long options = compiler.headroom$createBaseShaderOptions(device);
        try (ShadercIncludeResolve includes = compiler.headroom$createIncludeResolver(sources)) {
            pipeline.getShaderDefines().values().forEach((name, value) -> Shaderc.shaderc_compile_options_add_macro_definition(options, name, value));
            pipeline.getShaderDefines().flags().forEach(name -> Shaderc.shaderc_compile_options_add_macro_definition(options, name, ""));
            Shaderc.shaderc_compile_options_set_include_callbacks(options, includes, compiler.headroom$getIncludeResultRelease(), 0);
            return ShaderCompiler.preprocess(pipeline.getLocation().toString(), Shaderc.shaderc_vertex_shader, source, options);
        } finally {
            Shaderc.shaderc_compile_options_release(options);
        }
    }
}
