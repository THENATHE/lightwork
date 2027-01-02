package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.engine.entity.HeldPose;
import com.thenathe.lightwork.engine.entity.PoseHolder;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({LivingEntity.class, EntityRenderState.class})
abstract class PoseHolderMixin implements PoseHolder {
    @Unique
    private @Nullable HeldPose lightwork$heldPose;

    @Unique
    private int lightwork$busyUntil;

    @Override
    public @Nullable HeldPose lightwork$heldPose() {
        return lightwork$heldPose;
    }

    @Override
    public void lightwork$setHeldPose(@Nullable HeldPose pose) {
        lightwork$heldPose = pose;
    }

    @Override
    public int lightwork$busyUntil() {
        return lightwork$busyUntil;
    }

    @Override
    public void lightwork$setBusyUntil(int age) {
        lightwork$busyUntil = age;
    }
}
