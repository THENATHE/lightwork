package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.HeldPose;
import com.thenathe.headroom.entity.PoseHolder;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({LivingEntity.class, EntityRenderState.class})
abstract class PoseHolderMixin implements PoseHolder {
    @Unique
    private @Nullable HeldPose headroom$heldPose;

    @Unique
    private int headroom$busyUntil;

    @Override
    public @Nullable HeldPose headroom$heldPose() {
        return headroom$heldPose;
    }

    @Override
    public void headroom$setHeldPose(@Nullable HeldPose pose) {
        headroom$heldPose = pose;
    }

    @Override
    public int headroom$busyUntil() {
        return headroom$busyUntil;
    }

    @Override
    public void headroom$setBusyUntil(int age) {
        headroom$busyUntil = age;
    }
}
