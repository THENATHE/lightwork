package com.thenathe.headroom.mixin.client.chunks;

import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SodiumWorldRenderer.class)
public interface WorldRendererAccessor {
    @Accessor("renderSectionManager")
    RenderSectionManager headroom$sectionManager();
}
