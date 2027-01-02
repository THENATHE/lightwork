package com.thenathe.lightwork.engine.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.BatRenderState;
import net.minecraft.client.renderer.entity.state.BeeRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.client.renderer.entity.state.GuardianRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ParrotRenderState;
import net.minecraft.client.renderer.entity.state.SalmonRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.illager.SpellcasterIllager;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Works out the animation of far mobs in every second frame, and further away in every fourth. Only their limbs stand still in
 * between: where they are and where they face still changes in every frame.
 */
public final class AnimationThrottle {
    private static final Counter WORKED_OUT = Counter.of("entities.animation_throttle.worked_out");
    private static final Counter HELD = Counter.of("entities.animation_throttle.held");

    /** Blocks to a mob as tall as a player, without zoom. What is larger on screen has to be further away. */
    private static final double EVERY_SECOND_FRAME = 24;
    private static final double EVERY_FOURTH_FRAME = 48;
    private static final float USUAL_SIZE = 1.8f;
    /** Of the projection with a field of view of 70 degrees. */
    private static final float USUAL_VERTICAL_SCALE = 1.428148f;
    /** Lightwork makes the sun shadows of entities out of the game's picture, and up to here they are large enough to show it. */
    private static final double NEAR = 26;
    /** With few frames a second, steps of the same number of frames would be seen. */
    private static final long LONGEST = 55_000_000;
    /** Ticks for what the server tells a mob to do, such as the blow of an iron golem. */
    private static final int EVENT_LENGTH = 40;

    /** How far a part may be from where it should be, in parts of the picture's height. About four pixels of 1080. */
    private static final double LARGEST_SHIFT = 1 / 270.0;

    /** The speed of a part is only known from the frames before. */
    private static final double MARGIN = 0.75;

    private AnimationThrottle() {
    }

    /** For what the game is about to draw. */
    public static void decide(Entity entity, EntityRenderState state) {
        if (!(entity instanceof LivingEntity living) || !(state instanceof LivingEntityRenderState livingState)) {
            return;
        }
        PoseHolder holder = (PoseHolder) entity;
        int interval = EntityRows.ANIMATION_THROTTLE.isActive() && !isBusy(living) && !startsAtOnce(state)
                ? intervalAt(Math.sqrt(state.distanceToCameraSq), Math.max(state.boundingBoxHeight, state.boundingBoxWidth), verticalScale()) : 1;
        HeldPose pose = null;
        if (interval > 1) {
            pose = holder.lightwork$heldPose() == null ? new HeldPose() : holder.lightwork$heldPose();
            pose.startFrame(interval, System.nanoTime(), LONGEST, entity.getId(), livingState.yRot, livingState.xRot,
                    Math.max(state.boundingBoxHeight, state.boundingBoxWidth), MARGIN * largestShift(state));
        }
        holder.lightwork$setHeldPose(pose);
        ((PoseHolder) state).lightwork$setHeldPose(pose);
    }

    /** The server had the entity do something, which is how most animations other than walking start. */
    public static void onEvent(Entity entity) {
        if (entity instanceof LivingEntity) {
            ((PoseHolder) entity).lightwork$setBusyUntil(entity.tickCount + EVENT_LENGTH);
        }
    }

    /** Whether it does something that is over quickly, or that a player has to react to. */
    private static boolean isBusy(LivingEntity entity) {
        return entity.tickCount < ((PoseHolder) entity).lightwork$busyUntil() || entity.hurtTime > 0 || entity.deathTime > 0 || entity.getPose() != Pose.STANDING || entity.isSwinging()
                || entity.isUsingItem() || entity.isAutoSpinAttack() || entity instanceof Mob mob && mob.isAggressive()
                || entity instanceof SpellcasterIllager illager && illager.isCastingSpell();
    }

    /** In blocks at the distance of the mob. */
    private static double largestShift(EntityRenderState state) {
        return LARGEST_SHIFT * 2 * Math.sqrt(state.distanceToCameraSq) / verticalScale();
    }

    /**
     * What moves at full speed from the first moment, so that the frames before say nothing about it. Horses wag their tail
     * for less than half a second and lower their head or rear up in little more. Bats let go of the ceiling, bees and
     * parrots take off, guardians draw in their spikes, and a salmon out of the water beats faster at once.
     */
    private static boolean startsAtOnce(EntityRenderState state) {
        return switch (state) {
            case EquineRenderState horse -> horse.animateTail || isOnTheWay(horse.eatAnimation) || isOnTheWay(horse.standAnimation);
            case BatRenderState _, BeeRenderState _, ParrotRenderState _, GuardianRenderState _, SalmonRenderState _ -> true;
            default -> false;
        };
    }

    static boolean isOnTheWay(float animation) {
        return animation > 0 && animation < 1;
    }

    private static float verticalScale() {
        return Math.abs(Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix.m11());
    }

    static int intervalAt(double distance, float size, float verticalScale) {
        if (distance < NEAR) {
            return 1;
        }
        double seenFrom = distance * USUAL_SIZE / Math.max(size, 0.1f) * USUAL_VERTICAL_SCALE / verticalScale;
        return seenFrom > EVERY_FOURTH_FRAME ? 4 : seenFrom > EVERY_SECOND_FRAME ? 2 : 1;
    }

    /** Has the animation of this one worked out in this frame, for whoever draws it from close by. */
    static void showExactly(Object renderState) {
        if (renderState instanceof PoseHolder holder) {
            holder.lightwork$setHeldPose(null);
        }
    }

    /** Moves the parts of a model to where they belong. {@code workOut} does the same in the game's way. */
    public static void animate(Model<?> model, @Nullable Object renderState, Runnable workOut) {
        HeldPose pose = renderState instanceof PoseHolder holder ? holder.lightwork$heldPose() : null;
        if (pose == null) {
            workOut.run();
            return;
        }
        float[] held = pose.isHeld() ? pose.of(model) : null;
        if (held != null) {
            HELD.add();
            if (CheckMode.isOn()) {
                check(pose, model, held, (EntityRenderState) renderState, workOut);
            }
            HeldPose.apply(model, held);
            return;
        }
        WORKED_OUT.add();
        workOut.run();
        if (HeldPose.canHold(model)) {
            pose.keep(model);
        }
        if (CheckMode.isOn()) {
            pose.lastCorners = corners(model);
        }
    }

    /** The two can't be equal, but what stands still must not be seen. A tail that is somewhere else at once may be a frame late. */
    private static void check(HeldPose pose, Model<?> model, float[] held, EntityRenderState state, Runnable workOut) {
        HeldPose.apply(model, held);
        List<Vector3f> shown = corners(model);
        double limit = largestShift(state);
        CheckMode.compare(EntityRows.ANIMATION_THROTTLE, "the animation of " + state.entityType, shown, () -> {
            workOut.run();
            List<Vector3f> exact = corners(model);
            pose.hasJumped |= largestDistance(pose.lastCorners, exact) > limit;
            pose.lastCorners = exact;
            return exact;
        }, (ours, exact) -> pose.hasJumped || largestDistance(ours, exact) <= limit);
    }

    /** Two opposite corners of every box of a model, in blocks. */
    private static List<Vector3f> corners(Model<?> model) {
        List<Vector3f> corners = new ArrayList<>();
        model.root().visit(new PoseStack(), (pose, path, index, box) -> {
            corners.add(pose.pose().transformPosition(box.minX / 16, box.minY / 16, box.minZ / 16, new Vector3f()));
            corners.add(pose.pose().transformPosition(box.maxX / 16, box.maxY / 16, box.maxZ / 16, new Vector3f()));
        });
        return corners;
    }

    private static double largestDistance(@Nullable List<Vector3f> first, List<Vector3f> second) {
        if (first == null || first.size() != second.size()) {
            // another of its models, or check mode was only just turned on
            return 0;
        }
        double largest = 0;
        for (int i = 0; i < first.size(); i++) {
            largest = Math.max(largest, first.get(i).distance(second.get(i)));
        }
        return largest;
    }
}
