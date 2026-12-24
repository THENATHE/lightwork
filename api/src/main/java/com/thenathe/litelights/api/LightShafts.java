package com.thenathe.litelights.api;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.jspecify.annotations.Nullable;

/**
 * Who can give core what it needs to send rays through the air, for the ray traced sunbeams and the shafts of light
 * around lamps. Without anyone, or while rays can't be sent, core draws its other sunbeams.
 */
public final class LightShafts {
    private static @Nullable Source source;

    private LightShafts() {
    }

    public static void offer(Source offered) {
        source = offered;
    }

    public static @Nullable Source source() {
        return source;
    }

    /** All of it on the render thread. */
    public interface Source {
        /** Before the level is drawn, in every frame that is to have them, with what they are wanted for. */
        void prepare(boolean sun, boolean lamps);

        /** After the level, or null while there is nothing to send rays through. */
        @Nullable Rays rays();
    }

    /**
     * Addresses on the graphics card, for this frame only.
     *
     * @param sun         a {@code TracedSun} of {@code vibrancy:traced_sun.glsl}, or 0 while what is around the camera isn't
     *                    there yet
     * @param lamps       the {@code ShaftLamps} of {@code litelights:post/light_shafts}, or 0 for no lamps
     * @param blockAtlas  how much light each texel of the block textures lets through
     */
    public record Rays(long sun, long lamps, GpuTextureView blockAtlas) {
    }
}
