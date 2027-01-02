package com.thenathe.lightwork.api;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/**
 * The round shadow the game draws under an entity. It gives way to a real one and stays everywhere else, as
 * an entity without any looks like it floats. Lightwork's mob map and the lighting module's entity shadow maps each say
 * how much of a real shadow they give an entity, and the strongest decides; core's EntityShadowMixin applies it.
 */
public final class RoundShadows {
    /** What happens to the round shadows. */
    public enum Rule {
        /** Each gives way to a real shadow of the same entity. */
        GIVE_WAY,
        /** None anywhere while a light {@linkplain RealShadows#isCasting casts} real ones, as Lightwork did up to 1.3.8. */
        HIDE_ALL,
        /** All stay as the game draws them. */
        KEEP
    }

    /** The game draws no round shadow this far away, so there is nothing to work out. */
    private static final double GAME_REACH_SQUARED = 16.0 * 16.0;

    private static volatile List<RealShadows> sources = List.of();

    private static volatile Rule rule = Rule.GIVE_WAY;

    private RoundShadows() {
    }

    public static void setRule(Rule rule) {
        RoundShadows.rule = rule;
    }

    /** Adds a light with real shadows, for the rest of the session. */
    public static synchronized void giveWayTo(RealShadows source) {
        List<RealShadows> extended = new ArrayList<>(sources);
        extended.add(source);
        sources = List.copyOf(extended);
    }

    /** How much of the round shadow is left, from 0 (a real one takes its place) to 1 (as the game draws it). */
    public static float remaining(EntityRenderState state) {
        if (rule == Rule.KEEP || state.distanceToCameraSq >= GAME_REACH_SQUARED) {
            return 1.0f;
        }
        List<RealShadows> current = sources;
        if (rule == Rule.HIDE_ALL && current.stream().anyMatch(RealShadows::isCasting)) {
            return 0.0f;
        }
        float strongest = 0.0f;
        for (int i = 0; i < current.size() && strongest < 1.0f; i++) {
            strongest = Math.max(strongest, current.get(i).strengthFor(state));
        }
        return 1.0f - Math.clamp(strongest, 0.0f, 1.0f);
    }

    /** Lightens the pieces of the round shadow the game just made. */
    public static void fade(EntityRenderState state, float remaining) {
        state.shadowPieces.replaceAll(piece -> new EntityRenderState.ShadowPiece(
            piece.relativeX(), piece.relativeY(), piece.relativeZ(), piece.shapeBelow(), piece.alpha() * remaining));
    }

    /** For tests: no light has real shadows. */
    static void forget() {
        sources = List.of();
        rule = Rule.GIVE_WAY;
    }
}
