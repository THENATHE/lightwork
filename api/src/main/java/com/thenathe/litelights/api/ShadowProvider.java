package com.thenathe.litelights.api;

import org.jspecify.annotations.Nullable;

/**
 * One way of giving a kind of light its shadows. Each kind of light (block lights, the sun and moon, held
 * lights) has an interface of its own on top of this one, for what its shaders need, and any number of providers
 * for it. Whoever draws the light picks the provider the settings ask for, and goes back to one with a simpler
 * {@link #method} wherever that one is unavailable, fails or isn't ready, so every light always has a shadow.
 *
 * <p>Entities are part of the question: a provider says whether its own shadows have them, and where they
 * don't, they come from a map of entities beside it (docs/ARCHITECTURE.md, "Entity shadows").
 */
public interface ShadowProvider extends AutoCloseable {
    ShadowMethod method();

    /** Null if the provider works on this device. */
    @Nullable String unavailableReason();

    @Override
    void close();
}
