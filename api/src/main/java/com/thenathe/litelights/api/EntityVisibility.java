package com.thenathe.litelights.api;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The one place that knows which entities aren't there to be seen, asked by everything that draws them
 * or their shadows. An entity can be missing from the picture for two reasons:
 *
 * <ul>
 *   <li><b>Left out:</b> a {@link HiddenEntities} hides it, or it is further away than the game draws
 *   it. It has no body wherever the camera turns, so it must not have a shadow either.</li>
 *   <li><b>Out of sight:</b> it is outside the view, in a section that isn't visible, or behind blocks
 *   (the Entity Culling mod). Its shadow can still fall into the picture, so it goes on casting one.</li>
 * </ul>
 *
 * <p>The game's own drawing asks {@link #isHidden} too (EntityRenderDispatcherMixin in core), so what is
 * hidden here is missing from LiteLights' mob map, which replays the game's draws, and needs no other hook. For that map the
 * game also draws entities next to the picture whose shadow falls into it. {@link #isDrawnForShadow} tells these from what can
 * be seen.
 */
public final class EntityVisibility {
    /** Replaced whole when one is added, so the render thread never sees half a change. */
    private static volatile List<HiddenEntities> hiders = List.of();

    private static volatile IntPredicate drawnForShadows = entityId -> false;

    private EntityVisibility() {
    }

    /** For whoever has the game draw entities only for their shadows: whether an entity is one of them in this frame. */
    public static void drawnForShadowsBy(IntPredicate isDrawnForShadow) {
        drawnForShadows = isDrawnForShadow;
    }

    /** Whether the game draws this entity in this frame although it is out of sight. */
    public static boolean isDrawnForShadow(int entityId) {
        return drawnForShadows.test(entityId);
    }

    /** Adds a reason to leave entities out, for the rest of the session. */
    public static synchronized void hideBy(HiddenEntities hider) {
        List<HiddenEntities> extended = new ArrayList<>(hiders);
        extended.add(hider);
        hiders = List.copyOf(extended);
    }

    /** Whether the entity is left out on purpose. */
    public static boolean isHidden(int entityId) {
        List<HiddenEntities> current = hiders;
        for (int i = 0; i < current.size(); i++) {
            if (current.get(i).hides(entityId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether an entity the game isn't drawing this frame may still cast a shadow: true if it is only
     * out of sight, false if it is left out or too far from the camera for the game to draw.
     */
    public static boolean castsShadowUnseen(Entity entity, Vec3 camera) {
        return !isHidden(entity.getId()) && entity.shouldRender(camera.x, camera.y, camera.z);
    }

    /** For tests: nobody hides anything. */
    static void forget() {
        hiders = List.of();
        drawnForShadows = entityId -> false;
    }
}
