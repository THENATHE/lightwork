package com.thenathe.lightwork.engine.entity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class HeldPoseTest {
    private static final long FRAME = 5_000_000;
    private static final long LONGEST = 55_000_000;

    private final HeldPose pose = new HeldPose();
    private final Model<Object> body = model();
    private final Model<Object> armour = model();
    private long now = 1;

    @Test
    void aPoseIsHeldInEverySecondFrame() {
        untilHeld(body);
        assertNotNull(pose.of(body));
        nextFrame();
        assertFalse(pose.isHeld());
        pose.keep(body);
        nextFrame();
        assertTrue(pose.isHeld());
        assertArrayEquals(HeldPose.read(body, null), pose.of(body));
    }

    @Test
    void aMobThatWasBehindSomethingIsWorkedOutAgain() {
        untilHeld(body);
        nextFrame();
        assertFalse(pose.isHeld(), "worked out, but not drawn");
        nextFrame();
        assertFalse(pose.isHeld(), "what there is is from before it was hidden");
    }

    @Test
    void armourThatWasNotDrawnWithTheOthersIsWorkedOut() {
        pose.startFrame(2, now, LONGEST, 0, 0, 0, 1.8f, 0.1);
        pose.keep(armour);
        untilHeld(body);
        assertNotNull(pose.of(body));
        assertNull(pose.of(armour));
    }

    @Test
    void aTailThatIsLongerThanTheMobIsWideCountsForTurns() {
        ModelPart tail = new ModelPart(List.of(new ModelPart.Cube(0, 0, 0, 0, 0, 1, 1, 80, 0, 0, 0, false, 64, 64, Set.of(Direction.values()))), Map.of());
        Model<Object> guardian = model(tail);
        assertEquals(5, HeldPose.reachOf(guardian), 0.01);

        untilHeld(guardian);
        nextFrame();
        pose.keep(guardian);
        now += FRAME;
        pose.startFrame(2, now, LONGEST, 0, 1.5f, 0, 1.8f, 0.1);
        assertFalse(pose.isHeld(), "the end of the tail moves by more than a tenth of a block");
    }

    private void untilHeld(Model<?> drawn) {
        for (int i = 0; i < 4; i++) {
            nextFrame();
            if (pose.isHeld() && pose.of(drawn) != null) {
                return;
            }
            pose.keep(drawn);
        }
        throw new AssertionError("never held");
    }

    private void nextFrame() {
        now += FRAME;
        pose.startFrame(2, now, LONGEST, 0, 0, 0, 1.8f, 0.1);
    }

    private static Model<Object> model() {
        return model(new ModelPart(List.of(), Map.of()));
    }

    private static Model<Object> model(ModelPart root) {
        return new Model<>(root, null) {
        };
    }
}
