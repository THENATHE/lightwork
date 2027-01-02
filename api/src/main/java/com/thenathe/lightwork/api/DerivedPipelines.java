package com.thenathe.lightwork.api;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Pipelines made from another pipeline, by any part of the mod: the lighting module's entity pipelines without
 * face shading, Lightwork's shadow casters. Whoever makes some declares a {@link Kind} of them, which
 * keeps each variant and tells everyone else where it came from. So a part that meets a pipeline
 * it didn't make can treat it as the one it stands in for ({@link #original}), and needs no list of
 * the others' pipelines.
 */
public final class DerivedPipelines {
    private static final Map<RenderPipeline, Origin> ORIGINS = new ConcurrentHashMap<>();

    private DerivedPipelines() {
    }

    /** What a variant is to the pipeline it was made from. */
    public enum Role {
        /** Drawn in its place: the same vertices in the same places with the same holes, only coloured in another way. */
        STANDS_IN,
        /** Drawn for something else, such as a shadow map, or with other shaders altogether. */
        SEPARATE
    }

    private record Origin(RenderPipeline source, Role role) {
    }

    /** One way of making a variant, with every variant made so far. */
    public static final class Kind {
        private final Role role;
        private final Function<RenderPipeline, @Nullable RenderPipeline> make;
        /** Empty for pipelines that have no variant of this kind. */
        private final Map<RenderPipeline, Optional<RenderPipeline>> made = new ConcurrentHashMap<>();

        private Kind(Role role, Function<RenderPipeline, @Nullable RenderPipeline> make) {
            this.role = role;
            this.make = make;
        }

        /** The variant of a pipeline, made when it is first asked for, or null if it has none. */
        public @Nullable RenderPipeline of(RenderPipeline source) {
            // Asked for every draw: the plain look-up first, as computeIfAbsent may lock.
            Optional<RenderPipeline> known = made.get(source);
            return (known != null ? known : made.computeIfAbsent(source, this::create)).orElse(null);
        }

        private Optional<RenderPipeline> create(RenderPipeline source) {
            RenderPipeline variant = make.apply(source);
            if (variant != null) {
                ORIGINS.put(variant, new Origin(source, role));
            }
            return Optional.ofNullable(variant);
        }
    }

    /**
     * Declares a kind of variant, once, kept in a static field. {@code make} returns null for
     * pipelines without one, and must not ask for a variant of its own kind.
     */
    public static Kind kind(Role role, Function<RenderPipeline, @Nullable RenderPipeline> make) {
        return new Kind(role, make);
    }

    /** The pipeline a variant was made from, or null if it isn't one. */
    public static @Nullable RenderPipeline sourceOf(RenderPipeline pipeline) {
        Origin origin = ORIGINS.get(pipeline);
        return origin == null ? null : origin.source();
    }

    /** The pipeline this one stands in for, through any number of variants; itself if it stands in for none. */
    public static RenderPipeline original(RenderPipeline pipeline) {
        RenderPipeline current = pipeline;
        Origin origin = ORIGINS.get(current);
        while (origin != null && origin.role() == Role.STANDS_IN) {
            current = origin.source();
            origin = ORIGINS.get(current);
        }
        return current;
    }
}
