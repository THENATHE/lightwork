package com.thenathe.headroom.mixin.meshterrain;

import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.thenathe.headroom.meshterrain.NamedUniforms;
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FrontendRenderPass.class)
abstract class FrontendRenderPassMixin implements NamedUniforms {
    @Shadow
    @Final
    private RenderPassBackend backend;

    @Shadow
    @Final
    protected HashMap<String, Object> uniforms;

    @Override
    public RenderPassBackend headroom$backend() {
        return backend;
    }

    @Override
    public Map<String, Object> headroom$uniforms() {
        return uniforms;
    }
}
