package com.thenathe.lightwork.engine.entity;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.lightwork.engine.mixin.entity.SheetedRenderSetupAccessor;
import com.thenathe.lightwork.engine.mixin.entity.SheetedRenderTypeAccessor;
import com.thenathe.lightwork.engine.mixin.entity.SheetedTextureAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** The render types that differ from the game's only in that they use the sheet, one for all that are otherwise the same. */
final class SheetTypes {
    /** What a render type of the game's needs from the sheet. */
    record Sheeted(Identifier texture, RenderType onSheet) {
    }

    private record Kind(String name, List<@Nullable RenderPipeline> pipelines, LayeringTransform layering, boolean usesLightmap, boolean usesOverlay) {
    }

    private static final String TEXTURE = "Sampler0";
    /** For what can't use it. */
    private static final Sheeted NONE = new Sheeted(Identifier.withDefaultNamespace("none"), null);

    private final Identifier sheet;
    private final Map<RenderType, Sheeted> known = new WeakHashMap<>();
    private final Map<Kind, RenderType> kinds = new HashMap<>();

    SheetTypes(Identifier sheet) {
        this.sheet = sheet;
    }

    /** Null if it takes more than one texture, or moves it, as shimmer does. */
    @Nullable Sheeted of(RenderType renderType) {
        Sheeted sheeted = known.get(renderType);
        if (sheeted == null) {
            sheeted = find(renderType);
            known.put(renderType, sheeted);
        }
        return sheeted == NONE ? null : sheeted;
    }

    private Sheeted find(RenderType renderType) {
        SheetedRenderSetupAccessor setup = (SheetedRenderSetupAccessor) (Object) ((SheetedRenderTypeAccessor) renderType).lightwork$sheetSetup();
        Map<String, ?> textures = setup.lightwork$sheetTextures();
        if (textures.size() != 1 || !textures.containsKey(TEXTURE) || setup.lightwork$textureTransform() != TextureTransform.DEFAULT_TEXTURING) {
            return NONE;
        }
        SheetedTextureAccessor texture = (SheetedTextureAccessor) textures.get(TEXTURE);
        if (texture.lightwork$sampler().get() != null) {
            return NONE;
        }
        Function<@Nullable OitStage, @Nullable RenderPipeline> provider = setup.lightwork$pipelineProvider();
        List<@Nullable RenderPipeline> pipelines = new ArrayList<>();
        pipelines.add(provider.apply(null));
        for (OitStage stage : OitStage.values()) {
            pipelines.add(provider.apply(stage));
        }
        Kind kind = new Kind(((SheetedRenderTypeAccessor) renderType).lightwork$name(), pipelines, setup.lightwork$layeringTransform(),
                setup.lightwork$useLightmap(), setup.lightwork$useOverlay());
        return new Sheeted(texture.lightwork$sheetLocation(), kinds.computeIfAbsent(kind, key -> create(key, provider)));
    }

    /** With the same name, which mods go by. */
    private RenderType create(Kind kind, Function<@Nullable OitStage, @Nullable RenderPipeline> provider) {
        RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(provider).withTexture(TEXTURE, sheet).setLayeringTransform(kind.layering);
        if (kind.usesLightmap) {
            setup.useLightmap();
        }
        if (kind.usesOverlay) {
            setup.useOverlay();
        }
        return RenderType.create(kind.name, setup.createRenderSetup());
    }
}
