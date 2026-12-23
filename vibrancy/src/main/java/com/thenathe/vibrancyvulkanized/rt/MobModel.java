package com.thenathe.vibrancyvulkanized.rt;

import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What is known about one mob or block entity from frame to frame. */
final class MobModel {
    /** Where it stands in this frame, which the corners of {@link #pose} are relative to. */
    Vec3 position = Vec3.ZERO;
    int entityId = EntityGeometry.NO_ENTITY;
    MobPose pose = new MobPose();
    /** What {@link #structure} was built from. */
    MobPose built = new MobPose();
    MobStructures.@Nullable Model structure;
    boolean isBuilt;
    /** Which rays can meet it, see {@link AccelerationStructures#MASK_ENTITIES}. */
    int mask;
    long lastSeen;
    long lastBuilt;

    /** Whether rays can already meet it, even if not in the pose of this frame. */
    boolean isReady() {
        return isBuilt || pose.quads() == 0;
    }

    boolean isOutdated() {
        return isBuilt ? !pose.isSameAs(built) : pose.quads() > 0;
    }

    /** What is in the structure now is the pose of this frame. */
    void onBuilt(long frame) {
        MobPose old = built;
        built = pose;
        pose = old;
        isBuilt = true;
        lastBuilt = frame;
    }
}
