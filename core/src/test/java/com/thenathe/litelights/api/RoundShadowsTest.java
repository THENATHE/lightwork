package com.thenathe.litelights.api;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RoundShadowsTest {
    @AfterEach
    void forget() {
        RoundShadows.forget();
    }

    private static EntityRenderState near() {
        EntityRenderState state = new EntityRenderState();
        state.distanceToCameraSq = 25.0;
        return state;
    }

    @Test
    void withoutRealShadowsTheGamesStays() {
        assertEquals(1.0f, RoundShadows.remaining(near()));
        RoundShadows.giveWayTo(state -> 0.0f);
        assertEquals(1.0f, RoundShadows.remaining(near()));
    }

    @Test
    void theStrongestRealShadowDecidesAndTheyNeverAddUp() {
        RoundShadows.giveWayTo(state -> 0.25f);
        RoundShadows.giveWayTo(state -> 0.5f);
        RoundShadows.giveWayTo(state -> 0.25f);
        assertEquals(0.5f, RoundShadows.remaining(near()));
        RoundShadows.giveWayTo(state -> 7.0f);
        assertEquals(0.0f, RoundShadows.remaining(near()));
    }

    @Test
    void theOtherRulesKeepOrHideAllOfThem() {
        AtomicBoolean casting = new AtomicBoolean(true);
        RoundShadows.giveWayTo(new RealShadows() {
            @Override
            public float strengthFor(EntityRenderState state) {
                return 0.5f;
            }

            @Override
            public boolean isCasting() {
                return casting.get();
            }
        });
        RoundShadows.setRule(RoundShadows.Rule.KEEP);
        assertEquals(1.0f, RoundShadows.remaining(near()));
        RoundShadows.setRule(RoundShadows.Rule.HIDE_ALL);
        assertEquals(0.0f, RoundShadows.remaining(near()));
        casting.set(false);
        assertEquals(0.5f, RoundShadows.remaining(near()));
    }

    @Test
    void nobodyIsAskedWhereTheGameDrawsNone() {
        RoundShadows.giveWayTo(state -> {
            throw new AssertionError("asked for an entity too far away");
        });
        EntityRenderState state = near();
        state.distanceToCameraSq = 16.0 * 16.0;
        assertEquals(1.0f, RoundShadows.remaining(state));
    }

    @Test
    void fadingOnlyChangesHowDarkAPieceIs() {
        EntityRenderState state = near();
        state.shadowPieces.add(new EntityRenderState.ShadowPiece(1.0f, 2.0f, 3.0f, Shapes.empty(), 0.5f));
        RoundShadows.fade(state, 0.5f);
        assertEquals(new EntityRenderState.ShadowPiece(1.0f, 2.0f, 3.0f, Shapes.empty(), 0.25f), state.shadowPieces.getFirst());
    }
}
