package com.thenathe.lightwork.engine.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** How the parts of a far mob's models stood when they were last worked out, for the frames in between. */
public final class HeldPose {
    private static final int VALUES_PER_PART = 11;
    /** More models than any mob has. After a reload of the resources the ones before it are never asked for again. */
    private static final int MOST_MODELS = 16;
    /** Nanoseconds after which a part counts as half as quick as it was. A wagging tail stands still for a moment at each end. */
    private static final double HALF_FORGOTTEN = 500_000_000;

    /** The parts of a model, and the {@link #since} of the frame they are from. */
    private record Kept(float[] values, long since) {
    }

    private final Map<Model<?>, Kept> keptByModel = new IdentityHashMap<>();
    private long since;
    private double blocksPerNano;
    private float reach;
    /** How far the parts of its models are from its middle. The tail of a guardian ends far outside the box it is hit in. */
    private float modelReach;
    private float headYaw;
    private float headPitch;
    private int framesHeld;
    private boolean isHeld;
    /** Whether the mob was drawn since the last frame it was to be worked out in. Behind a wall it may not be. */
    private boolean isKept;

    /** Only in check mode: where the corners were in the last frame, and whether the game itself moved them by more than can be missed. */
    @Nullable List<Vector3f> lastCorners;
    boolean hasJumped;

    /**
     * Decides for one frame. {@code interval} says that the animation is worked out in every so many frames, but never less
     * often than {@code longest} nanoseconds, and at once when a part may have moved by more than {@code largestShift} blocks since.
     * {@code size} is that of the box around the mob. {@code turn} spreads the mobs over the frames.
     */
    void startFrame(int interval, long now, long longest, int turn, float headYaw, float headPitch, float size, double largestShift) {
        reach = Math.max(size, modelReach);
        isHeld = isKept && framesHeld < interval - 1 && now - since < longest
                && (now - since) * blocksPerNano + turnOf(headYaw, headPitch) * reach < largestShift;
        if (isHeld) {
            framesHeld++;
        } else {
            framesHeld = keptByModel.isEmpty() ? Math.floorMod(turn, interval) : 0;
            blocksPerNano *= Math.pow(0.5, (now - since) / HALF_FORGOTTEN);
            since = now;
            this.headYaw = headYaw;
            this.headPitch = headPitch;
            hasJumped = false;
            isKept = false;
        }
    }

    private double turnOf(float headYaw, float headPitch) {
        return Math.toRadians(Math.abs(Mth.wrapDegrees(headYaw - this.headYaw)) + Math.abs(headPitch - this.headPitch));
    }

    boolean isHeld() {
        return isHeld;
    }

    /** Nothing for a model that wasn't drawn in the frame the others are from. */
    float @Nullable [] of(Model<?> model) {
        Kept kept = keptByModel.get(model);
        return kept == null || kept.since != since ? null : kept.values;
    }

    void keep(Model<?> model) {
        if (keptByModel.size() >= MOST_MODELS && !keptByModel.containsKey(model)) {
            keptByModel.clear();
        }
        Kept before = keptByModel.get(model);
        if (before == null) {
            modelReach = Math.max(modelReach, reachOf(model));
        } else if (since > before.since) {
            blocksPerNano = Math.max(blocksPerNano, largestShift(model, before.values, reach) / (since - before.since));
        }
        keptByModel.put(model, new Kept(read(model, before == null ? null : before.values), since));
        isKept = true;
    }

    /** About how many blocks a part of the model has moved by. */
    static double largestShift(Model<?> model, float[] before, float reach) {
        if (before.length != model.allParts().size() * VALUES_PER_PART) {
            return 0;
        }
        double largest = 0;
        int at = 0;
        for (ModelPart part : model.allParts()) {
            double moved = Math.abs(part.x - before[at]) + Math.abs(part.y - before[at + 1]) + Math.abs(part.z - before[at + 2]);
            double turned = turn(part.xRot, before[at + 3]) + turn(part.yRot, before[at + 4]) + turn(part.zRot, before[at + 5]);
            largest = Math.max(largest, moved / 16 + turned * reach);
            at += VALUES_PER_PART;
        }
        return largest;
    }

    /** In blocks, to the side. */
    static float reachOf(Model<?> model) {
        float[] furthest = {0};
        Vector3f corner = new Vector3f();
        model.root().visit(new PoseStack(), (pose, path, index, box) -> {
            for (int i = 0; i < 8; i++) {
                pose.pose().transformPosition(((i & 1) == 0 ? box.minX : box.maxX) / 16, ((i & 2) == 0 ? box.minY : box.maxY) / 16,
                        ((i & 4) == 0 ? box.minZ : box.maxZ) / 16, corner);
                furthest[0] = Math.max(furthest[0], (float) Math.hypot(corner.x, corner.z));
            }
        });
        return furthest[0];
    }

    private static double turn(float angle, float before) {
        return Math.abs(Math.IEEEremainder(angle - before, 2 * Math.PI));
    }

    /** Whether all parts are the game's own. Those of mods that animate models in their own way are not. */
    static boolean canHold(Model<?> model) {
        for (ModelPart part : model.allParts()) {
            if (part.getClass() != ModelPart.class) {
                return false;
            }
        }
        return true;
    }

    static float[] read(Model<?> model, float @Nullable [] reused) {
        int length = model.allParts().size() * VALUES_PER_PART;
        float[] values = reused != null && reused.length == length ? reused : new float[length];
        int at = 0;
        for (ModelPart part : model.allParts()) {
            values[at++] = part.x;
            values[at++] = part.y;
            values[at++] = part.z;
            values[at++] = part.xRot;
            values[at++] = part.yRot;
            values[at++] = part.zRot;
            values[at++] = part.xScale;
            values[at++] = part.yScale;
            values[at++] = part.zScale;
            values[at++] = part.visible ? 1 : 0;
            values[at++] = part.skipDraw ? 1 : 0;
        }
        return values;
    }

    static void apply(Model<?> model, float[] values) {
        int at = 0;
        for (ModelPart part : model.allParts()) {
            part.x = values[at++];
            part.y = values[at++];
            part.z = values[at++];
            part.xRot = values[at++];
            part.yRot = values[at++];
            part.zRot = values[at++];
            part.xScale = values[at++];
            part.yScale = values[at++];
            part.zScale = values[at++];
            part.visible = values[at++] != 0;
            part.skipDraw = values[at++] != 0;
        }
    }
}
