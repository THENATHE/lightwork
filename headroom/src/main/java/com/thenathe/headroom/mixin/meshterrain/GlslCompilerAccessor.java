package com.thenathe.headroom.mixin.meshterrain;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.DeviceInfo;
import org.lwjgl.util.shaderc.ShadercIncludeResolve;
import org.lwjgl.util.shaderc.ShadercIncludeResultRelease;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GlslCompiler.class)
public interface GlslCompilerAccessor {
    @Accessor("includeResultRelease")
    ShadercIncludeResultRelease headroom$getIncludeResultRelease();

    @Invoker("createBaseShaderOptions")
    long headroom$createBaseShaderOptions(DeviceInfo device);

    @Invoker("createIncludeResolver")
    ShadercIncludeResolve headroom$createIncludeResolver(ShaderSource sources);
}
