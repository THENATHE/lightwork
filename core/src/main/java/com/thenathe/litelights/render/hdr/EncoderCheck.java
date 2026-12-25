package com.thenathe.litelights.render.hdr;

import java.util.function.BooleanSupplier;

/**
 * Whether the shader that makes HDR10's signal can be used. The game shows its first frames, the loading screen's,
 * before it has read any shader but its own, and a resource pack can replace this one by one that doesn't compile. So the
 * window only gets an HDR swapchain once the shader has compiled, and it is asked again after every resource reload.
 */
final class EncoderCheck {
    private enum State {
        /** No shader but the game's own can be compiled yet. */
        NOTHING_LOADED,
        UNTRIED,
        WORKS,
        BROKEN
    }

    private State state = State.NOTHING_LOADED;

    /** Shaders were read, for the first time or again. */
    void shadersLoaded() {
        state = State.UNTRIED;
    }

    boolean hasShaders() {
        return state != State.NOTHING_LOADED;
    }

    /** Whether it works. {@code compiles} is only asked the first time after {@link #shadersLoaded}. */
    boolean works(BooleanSupplier compiles) {
        if (state == State.UNTRIED) {
            state = compiles.getAsBoolean() ? State.WORKS : State.BROKEN;
        }
        return state == State.WORKS;
    }

    /** It compiled, and yet couldn't be drawn with. */
    void failed() {
        state = State.BROKEN;
    }

    boolean isBroken() {
        return state == State.BROKEN;
    }
}
