package com.thenathe.litelights.api;

import org.jspecify.annotations.Nullable;

/**
 * Who can give core what it needs to send rays from what mirrors, for the Ray Traced reflections. Without anyone, or while rays
 * can't be sent, core finds reflections on the screen.
 */
public final class ReflectionRays {
    private static @Nullable Source source;

    private ReflectionRays() {
    }

    public static void offer(Source offered) {
        source = offered;
    }

    public static @Nullable Source source() {
        return source;
    }

    /** All of it on the render thread. */
    public interface Source {
        /** Why there can't be any rays, or null. */
        @Nullable String unavailableReason();

        /**
         * Before the level is drawn, in every frame that is to have them. Returns the address on the graphics card of a
         * {@code TracedReflections} of {@code vibrancy:traced_reflections.glsl}, which is filled in before the level gets there,
         * or 0 while there is nothing to send rays through.
         *
         * @param reach how far rays go, in blocks
         */
        long prepare(float reach);

        /** No frame wants them for now. What was only there for them goes. */
        void stop();
    }
}
