package com.thenathe.headroom.mixin.entity;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSetup.class)
public interface SheetedRenderSetupAccessor {
    @Accessor("pipelineProvider")
    Function<@Nullable OitStage, @Nullable RenderPipeline> headroom$pipelineProvider();

    /** Each is a {@link SheetedTextureAccessor}. */
    @Accessor("textures")
    Map<String, ?> headroom$textures();

    @Accessor("textureTransform")
    TextureTransform headroom$textureTransform();

    @Accessor("layeringTransform")
    LayeringTransform headroom$layeringTransform();

    @Accessor("useLightmap")
    boolean headroom$useLightmap();

    @Accessor("useOverlay")
    boolean headroom$useOverlay();
}
