package com.thenathe.litelights.api;

/**
 * A part of the mod that leaves entities out of the picture on purpose, such as density culling. Handed over once
 * to {@link EntityVisibility#hideBy}; plain Java, so it can be written and tested without the game.
 */
@FunctionalInterface
public interface HiddenEntities {
    /**
     * Whether the entity with this network id is left out this frame. Asked on the render thread, several times a
     * frame for every entity, so it should be a look into a set made beforehand. The answer may change between
     * frames, never within one.
     */
    boolean hides(int entityId);
}
