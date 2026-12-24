package com.thenathe.headroom.mixin.entity;

import com.mojang.renderpearl.api.textures.GpuSampler;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
public interface SheetedTextureAccessor {
    @Accessor("location")
    Identifier headroom$location();

    /** Gives null for the texture's own. */
    @Accessor("sampler")
    Supplier<@Nullable GpuSampler> headroom$sampler();
}
