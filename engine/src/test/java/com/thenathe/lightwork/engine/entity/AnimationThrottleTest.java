package com.thenathe.lightwork.engine.entity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnimationThrottleTest {
    private static final float NO_ZOOM = 1.428148f;
    private static final long LONGEST = 100;

    private final ModelPart arm = new ModelPart(List.of(), Map.of());
    private final Model<?> model = new Model.Simple(new ModelPart(List.of(), Map.of("arm", arm)), texture -> null);

    @Test
    @DisplayName("a mob as tall as a player moves in every second frame past 24 blocks and in every fourth past 48")
    void byDistance() {
        assertEquals(1, AnimationThrottle.intervalAt(23, 1.8f, NO_ZOOM));
        assertEquals(2, AnimationThrottle.intervalAt(27, 1.8f, NO_ZOOM));
        assertEquals(2, AnimationThrottle.intervalAt(47, 1.8f, NO_ZOOM));
        assertEquals(4, AnimationThrottle.intervalAt(49, 1.8f, NO_ZOOM));
    }

    @Test
    @DisplayName("what is larger on screen has to be further away, and nothing near is slowed")
    void bySizeOnScreen() {
        assertEquals(1, AnimationThrottle.intervalAt(47, 3.6f, NO_ZOOM));
        assertEquals(1, AnimationThrottle.intervalAt(80, 1.8f, NO_ZOOM * 4));
        assertEquals(1, AnimationThrottle.intervalAt(25, 0.4f, NO_ZOOM));
        assertEquals(4, AnimationThrottle.intervalAt(27, 0.4f, NO_ZOOM));
    }

    @Test
    @DisplayName("a pose is held for the frames in between, and never for long")
    void heldFrames() {
        HeldPose pose = new HeldPose();
        pose.startFrame(4, 0, LONGEST, 0, 0, 0, 1, 0.1);
        assertFalse(pose.isHeld(), "nothing was kept yet");
        pose.keep(model);
        for (int frame = 1; frame <= 3; frame++) {
            pose.startFrame(4, frame, LONGEST, 0, 0, 0, 1, 0.1);
            assertTrue(pose.isHeld());
        }
        pose.startFrame(4, 4, LONGEST, 0, 0, 0, 1, 0.1);
        assertFalse(pose.isHeld());
        pose.startFrame(4, 4 + LONGEST, LONGEST, 0, 0, 0, 1, 0.1);
        assertFalse(pose.isHeld(), "too old");
    }

    @Test
    @DisplayName("a horse is only slowed while its head is down, up or raised all the way")
    void horseHeads() {
        assertFalse(AnimationThrottle.isOnTheWay(0));
        assertTrue(AnimationThrottle.isOnTheWay(0.05f));
        assertTrue(AnimationThrottle.isOnTheWay(0.95f));
        assertFalse(AnimationThrottle.isOnTheWay(1));
    }

    @Test
    @DisplayName("a head that turns is worked out at once")
    void turningHead() {
        HeldPose pose = new HeldPose();
        pose.startFrame(4, 0, LONGEST, 0, 178, 0, 1, 0.1);
        pose.keep(model);
        pose.startFrame(4, 1, LONGEST, 0, -179, 0, 1, 0.1);
        assertTrue(pose.isHeld(), "three degrees, across the seam");
        pose.startFrame(4, 2, LONGEST, 0, -170, 0, 1, 0.1);
        assertFalse(pose.isHeld());
        pose.startFrame(4, 3, LONGEST, 0, -170, 10, 1, 0.1);
        assertFalse(pose.isHeld());
    }

    @Test
    @DisplayName("a part that moves quickly is worked out before it has moved too far")
    void quickParts() {
        HeldPose pose = new HeldPose();
        pose.startFrame(4, 0, LONGEST, 0, 0, 0, 1, 0.1);
        pose.keep(model);
        pose.startFrame(4, LONGEST, LONGEST, 0, 0, 0, 1, 0.1);
        arm.yRot = 0.5f;
        pose.keep(model);
        pose.startFrame(4, LONGEST + 10, LONGEST, 0, 0, 0, 1, 0.1);
        assertTrue(pose.isHeld(), "a twentieth of a block so far");
        pose.startFrame(4, LONGEST + 30, LONGEST, 0, 0, 0, 1, 0.1);
        assertFalse(pose.isHeld());
    }

    @Test
    @DisplayName("mobs that come into view together take turns")
    void turns() {
        HeldPose pose = new HeldPose();
        pose.startFrame(4, 0, LONGEST, 7, 0, 0, 1, 0.1);
        pose.keep(model);
        pose.startFrame(4, 1, LONGEST, 7, 0, 0, 1, 0.1);
        assertFalse(pose.isHeld(), "its turn is the frame after the first");
    }

    @Test
    @DisplayName("a held pose brings back everything that moves a part")
    void parts() {
        arm.setPos(1, 2, 3);
        arm.setRotation(0.1f, 0.2f, 0.3f);
        arm.xScale = 2;
        arm.visible = false;
        arm.skipDraw = true;
        HeldPose pose = new HeldPose();
        pose.keep(model);
        float[] held = pose.of(model).clone();

        arm.resetPose();
        arm.visible = true;
        arm.skipDraw = false;
        HeldPose.apply(model, held);
        assertArrayEquals(held, HeldPose.read(model, null));
        assertEquals(0.2f, arm.yRot);
        assertFalse(arm.visible);
        assertTrue(arm.skipDraw);
    }
}
