package com.thenathe.headroom.mixin.meshterrain;

import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.thenathe.headroom.meshterrain.BackedPass;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FrontendRenderPass.class)
abstract class FrontendRenderPassMixin implements BackedPass {
    @Shadow
    @Final
    private RenderPassBackend backend;

    @Override
    public RenderPassBackend headroom$backend() {
        return backend;
    }
}
