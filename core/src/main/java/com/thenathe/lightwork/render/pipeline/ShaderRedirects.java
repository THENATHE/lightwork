package com.thenathe.lightwork.render.pipeline;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.render.compat.SodiumSupport;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The shaders Lightwork replaces. Pipelines keep their own definitions (vertex formats, defines,
 * blending); only the shader source they compile is swapped for the Lightwork version, which
 * takes the same inputs and defines and adds the Lightwork shading.
 *
 * <p>Swapping the shader id at pipeline build time, rather than overriding the vanilla shader
 * files through a resource pack, means no pack order can silently drop Lightwork's shaders, and a
 * resource pack that overrides vanilla's terrain shader cannot break ours. If a replaced shader
 * fails to compile, the pipeline is compiled again with the original shader (see
 * {@link PipelineVariants#fallbackFor}).
 */
public final class ShaderRedirects {
    private static final Map<Identifier, Identifier> VANILLA = Map.of(
        Identifier.withDefaultNamespace("core/terrain"), LightworkClient.id("core/terrain"),
        Identifier.withDefaultNamespace("core/entity"), LightworkClient.id("core/entity"),
        Identifier.withDefaultNamespace("core/item"), LightworkClient.id("core/item"),
        Identifier.withDefaultNamespace("core/block"), LightworkClient.id("core/block"),
        Identifier.withDefaultNamespace("core/clouds"), LightworkClient.id("core/clouds")
    );
    /** Sodium's single chunk shader, used for every terrain pass. */
    private static final Identifier SODIUM_TERRAIN = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
    private static final Identifier LIGHTWORK_SODIUM_TERRAIN = LightworkClient.id("sodium/block_layer_opaque");
    /** Folders with the shaders of the lighting and engine modules, which report and replace their pipelines themselves. */
    static final Set<String> OTHER_MODULES = Set.of("ambient", "dynamic_light", "entity_illumination", "entity_layers", "lamp_rays", "lamps_together",
        "raytraced_light", "sky_light", "subtle_light", "surface_depth", "traced_mobs", "traced_surfaces", "entity");

    private ShaderRedirects() {
    }

    /** The replacement for a shader, or null to keep it. */
    public static @Nullable Identifier redirect(ShaderType type, Identifier shader) {
        Identifier vanilla = VANILLA.get(shader);
        if (vanilla != null) {
            return vanilla;
        }
        if (shader.equals(SODIUM_TERRAIN) && SodiumSupport.shaderOverrideEnabled()) {
            return LIGHTWORK_SODIUM_TERRAIN;
        }
        return null;
    }

    /** Whether it is a shader of the renderer or of far terrain, and not one of the lighting or engine module. */
    public static boolean isLightworkShader(Identifier shader) {
        return shader.getNamespace().equals(LightworkClient.NAMESPACE)
            && !OTHER_MODULES.contains(shader.getPath().substring(0, Math.max(shader.getPath().indexOf('/'), 0)));
    }

    /** The original shader a Lightwork replacement stands in for. */
    public static @Nullable Identifier original(Identifier lightworkShader) {
        if (lightworkShader.equals(LIGHTWORK_SODIUM_TERRAIN)) {
            return SODIUM_TERRAIN;
        }
        for (Map.Entry<Identifier, Identifier> entry : VANILLA.entrySet()) {
            if (entry.getValue().equals(lightworkShader)) {
                return entry.getKey();
            }
        }
        return null;
    }
}
