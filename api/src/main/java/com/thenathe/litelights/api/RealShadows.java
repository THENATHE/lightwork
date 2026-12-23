package com.thenathe.litelights.api;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/**
 * A light that casts real shadows of entities, as {@link RoundShadows} sees it. Says how strong they are and
 * not how they are made, so it stays the same whichever {@link ShadowMethod} the light uses.
 */
@FunctionalInterface
public interface RealShadows {
    /**
     * How much of a shadow the light gives this entity: 0 for none, 1 for one that takes the round
     * shadow's place. Asked while the entity is extracted, after its position and light are known.
     */
    float strengthFor(EntityRenderState state);

    /** Whether the light casts shadows of entities at all this frame, for {@link RoundShadows.Rule#HIDE_ALL}. */
    default boolean isCasting() {
        return false;
    }
}
