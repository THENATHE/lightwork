package com.thenathe.vibrancyvulkanized.rt;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps track of which mobs are there and which of them have to be built again. A mob that only moves keeps its structure and
 * is put somewhere else, one that stands still costs nothing, and one that isn't there any more is out of the scene in the
 * same frame. Its structure is kept for a while, as it may only be on the other side of a wall.
 */
final class MobModels {
    /** Frames after which the structure of something that is gone is let go. */
    static final int KEPT_FRAMES = 200;
    /** Blocks at which a mob waits twice as long for its turn as one next to the camera. */
    private static final double HALF_AS_URGENT = 16.0;

    private final Map<Object, MobModel> models = new HashMap<>();
    private final List<MobModel> present = new ArrayList<>();
    private long frame;
    private int waiting;

    /** Has to be called once a frame. Nothing is there until {@link #add} says so. */
    void begin() {
        frame++;
        present.clear();
    }

    /**
     * The model of what {@code key} stands for, with an empty pose if this is the first time in this frame. Several parts can
     * be added to the same one.
     */
    MobModel add(Object key, Vec3 position) {
        MobModel model = models.computeIfAbsent(key, unknown -> new MobModel());
        if (model.lastSeen != frame) {
            model.lastSeen = frame;
            model.position = position;
            model.pose.clear();
            model.mask = 0;
            present.add(model);
        }
        return model;
    }

    List<MobModel> present() {
        return present;
    }

    int size() {
        return models.size();
    }

    /**
     * Those to build in this frame with no more than {@code mostTriangles} altogether. What was never built comes first, then
     * what has waited longest for its distance to the camera. The first always fits, or a very large one would never get its turn.
     */
    List<MobModel> chooseOutdated(Vec3 camera, int mostTriangles) {
        List<MobModel> outdated = new ArrayList<>();
        for (MobModel model : present) {
            if (model.isOutdated()) {
                outdated.add(model);
            }
        }
        outdated.sort(Comparator.comparing((MobModel model) -> model.isBuilt)
                .thenComparingDouble(model -> model.isBuilt ? -urgency(model, camera) : model.position.distanceToSqr(camera)));

        int triangles = 0;
        List<MobModel> chosen = new ArrayList<>();
        for (MobModel model : outdated) {
            if (!chosen.isEmpty() && triangles + model.pose.triangles() > mostTriangles) {
                break;
            }
            triangles += model.pose.triangles();
            chosen.add(model);
        }
        waiting = outdated.size() - chosen.size();
        return chosen;
    }

    private double urgency(MobModel model, Vec3 camera) {
        return (frame - model.lastBuilt) / (1.0 + model.position.distanceTo(camera) / HALF_AS_URGENT);
    }

    void onBuilt(MobModel model) {
        model.onBuilt(frame);
    }

    /** How many {@link #chooseOutdated} had to leave for later. */
    int waiting() {
        return waiting;
    }

    long bytes() {
        long bytes = 0;
        for (MobModel model : models.values()) {
            bytes += model.structure == null ? 0 : model.structure.bytes();
        }
        return bytes;
    }

    void clear(Consumer<MobModel> onForgotten) {
        models.values().forEach(onForgotten);
        models.clear();
        present.clear();
    }

    /** Forgets what hasn't been there for a while. */
    void forgetOld(Consumer<MobModel> onForgotten) {
        for (Iterator<MobModel> iterator = models.values().iterator(); iterator.hasNext(); ) {
            MobModel model = iterator.next();
            if (frame - model.lastSeen > KEPT_FRAMES) {
                iterator.remove();
                onForgotten.accept(model);
            }
        }
    }
}
