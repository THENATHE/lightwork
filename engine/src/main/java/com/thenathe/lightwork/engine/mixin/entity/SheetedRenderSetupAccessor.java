package com.thenathe.lightwork.engine.mixin.entity;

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
    Function<@Nullable OitStage, @Nullable RenderPipeline> lightwork$pipelineProvider();

    /** Each is a {@link SheetedTextureAccessor}. */
    @Accessor("textures")
    Map<String, ?> lightwork$sheetTextures();

    @Accessor("textureTransform")
    TextureTransform lightwork$textureTransform();

    @Accessor("layeringTransform")
    LayeringTransform lightwork$layeringTransform();

    @Accessor("useLightmap")
    boolean lightwork$useLightmap();

    @Accessor("useOverlay")
    boolean lightwork$useOverlay();
}
