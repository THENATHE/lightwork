package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.thenathe.lightwork.lighting.SkyLight;
import com.thenathe.lightwork.lighting.ambient.AmbientTerrain;
import java.nio.ByteBuffer;
import java.util.Collection;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * What coloured glass and water do to the sun's light in Realtime and Ray Traced, where terrain is drawn with that light in
 * it. They are on maps of sky light's own, see {@link SkyShadowProvider#useOnlyTints}. Terrain reads them in variants of its
 * pipelines, see {@link AmbientTerrain}, and only while there is something on them.
 */
public final class SunTint {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int UNIFORM_BYTES = 2 * 64 + 16;

    private static final BindGroupLayout UNIFORM_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_SunTint", UniformType.UNIFORM_BUFFER)
            .build();

    private static final ByteBuffer UNIFORM_DATA = MemoryUtil.memAlloc(UNIFORM_BYTES);
    private static GpuBuffer uniforms;
    private static boolean isActive;
    private static boolean isBroken;

    private SunTint() {
    }

    /** Whether terrain has to be drawn with it in this frame. */
    public static boolean isActive() {
        return isActive;
    }

    /**
     * Outside of render passes, after the maps were drawn. The matrices are for positions relative to the camera.
     *
     * @param rightShare how much of the colour comes from the right half of the map
     * @param isNeeded   whether there is anything on the maps
     */
    public static void update(Matrix4fc toLeft, Matrix4fc toRight, float rightShare, boolean isNeeded) {
        isActive = isNeeded && !isBroken;

        if (!isActive) {
            return;
        }

        if (uniforms == null) {
            uniforms = RenderSystem.getDevice().createBuffer(() -> "Sun tint", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
        }

        UNIFORM_DATA.clear();
        toLeft.get(0, UNIFORM_DATA);
        toRight.get(64, UNIFORM_DATA);
        UNIFORM_DATA.putFloat(128, rightShare).putFloat(132, 0.0F).putFloat(136, 0.0F).putFloat(140, 0.0F);
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), UNIFORM_DATA);
    }

    public static void addLayouts(Collection<BindGroupLayout> layouts) {
        layouts.add(UNIFORM_LAYOUT);
        layouts.add(SkyLight.getShadows().getTintLayout());
    }

    public static void bind(RenderPass pass) {
        if (isActive) {
            pass.setUniform("u_SunTint", uniforms);
            SkyLight.getShadows().bindTints(pass);
        }
    }

    /** When a driver rejects terrain with it. Light behind coloured glass then stays white. */
    public static void giveUp() {
        if (!isBroken) {
            isBroken = true;
            isActive = false;
            LOGGER.error("(Lightwork lighting) Glass can't colour the sun's light on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    public static void retry() {
        isBroken = false;
    }

    public static void close() {
        isActive = false;

        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
        }
    }
}
