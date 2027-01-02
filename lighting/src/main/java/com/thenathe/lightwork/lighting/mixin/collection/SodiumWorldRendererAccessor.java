package com.thenathe.lightwork.lighting.mixin.collection;

import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SodiumWorldRenderer.class)
public interface SodiumWorldRendererAccessor {
    @Accessor("renderSectionManager")
    RenderSectionManager lightwork$renderSectionManager();

    @Accessor("uniformBufferManager")
    UniformBufferManager lightwork$uniformBufferManager();

    @Accessor("useTranslucencySorting")
    boolean lightwork$useTranslucencySorting();
}
