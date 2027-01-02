package com.thenathe.lightwork.engine.entity;

import org.jspecify.annotations.Nullable;

/** A mob, or a frame's picture of one, whose animation is worked out in some frames only. Null while it is in every frame. */
public interface PoseHolder {
    @Nullable HeldPose lightwork$heldPose();

    void lightwork$setHeldPose(@Nullable HeldPose pose);

    /** The age in ticks until which it does something that has to be seen in full. */
    int lightwork$busyUntil();

    void lightwork$setBusyUntil(int age);
}
