package com.thenathe.lightwork.lighting.render;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.thenathe.lightwork.api.ShadowProvider;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.List;

/**
 * Decides which points a block light reaches past terrain. The light itself (falloff, colour, specular, fog) and
 * {@linkplain EntityShadowMaps entity shadows} are the same for every provider, only the shader's {@code terrainShadow}
 * differs.
 *
 * <p>{@link ShadowMapProvider} works on every device and is the fallback for all others, also for single lights that another
 * provider isn't ready for.
 */
public interface LightShadowProvider extends ShadowProvider {
    /** Shader define that selects this provider's implementation in {@code shadow_term.glsl}. */
    String getShaderDefine();

    /** The fragment shader, for providers that need more from GLSL than all devices have. */
    default String getFragmentShader() {
        return "dynamic_light/render";
    }

    /** The textures and buffers that implementation reads. */
    BindGroupLayout getBindGroupLayout();

    /**
     * Whether the shader has the {@code u_ShadowData} push constant, which {@link #writeShadowData} fills. The light uses 64
     * of the 128 bytes that every device has.
     */
    default boolean hasShadowData() {
        return false;
    }

    /**
     * Whether {@code terrainShadow} has the shadows of entities too for this light, which then gets none from
     * {@link EntityShadowMaps} where it is drawn with this provider. Asked for each light after {@link #update}, as a provider
     * can have them for the nearest only, and can lose them when something fails. The place for ray traced entity shadows, see
     * "Ray traced entity shadows" in docs/ARCHITECTURE.md.
     */
    default boolean hasEntityShadows(RaytracedLight light) {
        return false;
    }

    /**
     * Called every frame before any light is drawn and outside of render passes. {@code lights} is all this provider should be
     * ready for, nearest first, {@code visible} the ones about to be drawn.
     */
    void update(List<RaytracedLight> lights, List<RaytracedLight> visible, LightFrame frame);

    /** Until this is true, lights are drawn with {@link ShadowMapProvider}, or not at all if this is that. */
    boolean isReady(RaytracedLight light);

    /** Binds what {@link #getBindGroupLayout} declares, and returns the flags to pass to the shader. */
    int bind(RenderPass pass, RaytracedLight light);

    /** Has to write exactly one vec4 if {@link #hasShadowData} is set. */
    default void writeShadowData(PushConstants constants, RaytracedLight light) {
    }

    /** Blocks near the light changed. */
    void invalidate(RaytracedLight light);

    /** The light is gone. */
    void release(RaytracedLight light);
}
