package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.lightwork.engine.client.KeptShaders;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.ShaderDefines;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GlslCompiler.class)
abstract class KeptShadersMixin {
    @WrapMethod(method = "compileToSpv")
    private ByteBuffer lightwork$translateOnce(String name, String source, ShaderType type, ShaderDefines defines, ShaderSource sources, DeviceInfo device,
                                              Operation<ByteBuffer> original) {
        return KeptShaders.translate(name, source, type, defines, sources, device, from -> original.call(name, source, type, defines, from, device));
    }
}
