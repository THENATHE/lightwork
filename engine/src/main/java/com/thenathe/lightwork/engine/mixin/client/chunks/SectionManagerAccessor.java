package com.thenathe.lightwork.engine.mixin.client.chunks;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSectionManager.class)
public interface SectionManagerAccessor {
    @Accessor("renderSections")
    SectionStorage lightwork$sections();
}
