package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.world.WorldRows;
import com.thenathe.headroom.world.entity.FarMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Mobs look for something new to do in every second tick. Far from all players they do it in every eighth, and go on with
 * what they are doing in between. One that is hurt or after somebody thinks as always.
 */
@Mixin(Mob.class)
abstract class FarMobMixin extends LivingEntity implements FarMob {
    @Unique
    private static final Counter HEADROOM$LEFT_OUT = Counter.of("world.far_mob_ai.left_out");
    @Unique
    private static final double HEADROOM$FAR = 64;
    @Unique
    private static final int HEADROOM$TICKS_BETWEEN_LOOKS = 20;

    @Unique
    private boolean headroom$isFar;
    @Unique
    private int headroom$nextLook;

    private FarMobMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Shadow
    public abstract @Nullable LivingEntity getTarget();

    @WrapOperation(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tick()V"))
    private void headroom$thinkLess(GoalSelector goals, Operation<Void> original) {
        if (WorldRows.FAR_MOB_AI.isActive() && (tickCount + getId()) % 8 != 0 && tickCount > 1 && headroom$isFar()) {
            HEADROOM$LEFT_OUT.add();
            goals.tickRunningGoals(true);
        } else {
            original.call(goals);
        }
    }

    @Override
    public boolean headroom$isFar() {
        if (hurtTime > 0 || getTarget() != null) {
            return false;
        }
        if (tickCount >= headroom$nextLook) {
            headroom$nextLook = tickCount + HEADROOM$TICKS_BETWEEN_LOOKS;
            headroom$isFar = !level().hasNearbyAlivePlayer(getX(), getY(), getZ(), HEADROOM$FAR);
        }
        return headroom$isFar;
    }
}
