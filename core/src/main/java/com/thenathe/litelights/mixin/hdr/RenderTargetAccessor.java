package com.thenathe.litelights.mixin.hdr;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.GpuFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The window's target is made once for the whole session; HDR changes its format with the next resize. */
@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
    @Mutable
    @Accessor("colorFormat")
    void litelights$setColorFormat(GpuFormat format);
}
