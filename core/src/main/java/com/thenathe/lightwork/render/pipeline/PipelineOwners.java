package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.lightwork.api.DerivedPipelines;
import com.thenathe.lightwork.render.api.RenderFeature;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Which render feature a pipeline with Lightwork shaders belongs to, so a shader that fails to
 * compile is reported on that feature's settings row and nowhere else.
 *
 * <p>Pipelines that swap in a Lightwork replacement for vanilla's or Sodium's shader belong to the
 * shading (the light model and shadows) without being claimed. Pipelines with Lightwork's own
 * shaders (post passes, the shadow casters) are claimed by the feature that builds them, before
 * they are first drawn; an unclaimed one counts as post-processing.
 */
public final class PipelineOwners {
    private static final Map<RenderPipeline, RenderFeature> CLAIMS = new ConcurrentHashMap<>();

    private PipelineOwners() {
    }

    public static void claim(RenderFeature feature, RenderPipeline... pipelines) {
        for (RenderPipeline pipeline : pipelines) {
            CLAIMS.put(pipeline, feature);
        }
    }

    /** The feature that owns a pipeline, or null if it uses no Lightwork shader. */
    public static @Nullable RenderFeature ownerOf(RenderPipeline pipeline) {
        // One that stands in for a claimed pipeline is drawn for the same feature.
        RenderFeature claimed = CLAIMS.getOrDefault(pipeline, CLAIMS.get(DerivedPipelines.original(pipeline)));
        if (claimed != null) {
            return claimed;
        }
        boolean usesLightworkShader = false;
        for (Identifier shader : pipeline.getShaders().values()) {
            if (!ShaderRedirects.isLightworkShader(shader)) {
                continue;
            }
            usesLightworkShader = true;
            Identifier original = ShaderRedirects.original(shader);
            if (original != null) {
                return shadingFeatureFor(original);
            }
        }
        return usesLightworkShader ? RenderFeature.POST_PROCESSING : null;
    }

    private static RenderFeature shadingFeatureFor(Identifier originalShader) {
        if (originalShader.getNamespace().equals("sodium")) {
            return RenderFeature.SODIUM_TERRAIN;
        }
        return switch (originalShader.getPath()) {
            case "core/terrain" -> RenderFeature.TERRAIN_SHADING;
            // Vanilla's cloud pipelines with Lightwork's cloud shader belong to the Clouds row.
            case "core/clouds" -> RenderFeature.CLOUDS;
            default -> RenderFeature.ENTITY_SHADING;
        };
    }
}
