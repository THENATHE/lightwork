package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import com.thenathe.lightwork.engine.world.entity.FarMob;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The same as {@link FarMobMixin} for villagers, axolotls, allays and the others that have a brain in place of goals. They look for
 * something new to do in every tick, and far from all players in every third. What they notice, remember and are doing goes on
 * in every tick, and so does everything while they fight, flee, hide, hunt or play dead.
 */
@Mixin(Brain.class)
abstract class FarBrainMixin<E extends LivingEntity> {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("world.far_mob_ai.brains_left_out");
    /** Some behaviors only start in ticks that can be divided by 7, 10 or 40, so this can't share a divisor with those. */
    @Unique
    private static final int LIGHTWORK$TICKS_BETWEEN_THOUGHTS = 3;
    @Unique
    private static final Set<Activity> LIGHTWORK$CALM = Set.of(Activity.CORE, Activity.IDLE, Activity.WORK, Activity.PLAY, Activity.REST, Activity.MEET);

    @Shadow
    @Final
    private Set<Activity> activeActivities;

    @Shadow
    public abstract boolean hasMemoryValue(MemoryModuleType<?> type);

    @Inject(method = "startEachNonRunningBehavior", at = @At("HEAD"))
    private void lightwork$lookAround(ServerLevel level, E body, CallbackInfo callback, @Share("isResting") LocalBooleanRef isResting) {
        isResting.set(WorldRows.FAR_MOB_AI.isActive() && body.tickCount > 1 && (body.tickCount + body.getId()) % LIGHTWORK$TICKS_BETWEEN_THOUGHTS != 0
                && LIGHTWORK$CALM.containsAll(activeActivities) && !hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                && body instanceof FarMob mob && mob.lightwork$isFar());
        if (isResting.get()) {
            LIGHTWORK$LEFT_OUT.add();
        }
    }

    /** Walking to a place that was picked starts at once, as it counts how long it has to wait by how often it is asked. */
    @WrapOperation(method = "startEachNonRunningBehavior", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;tryStart(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;J)Z"))
    private boolean lightwork$thinkLess(BehaviorControl<E> behavior, ServerLevel level, LivingEntity body, long time, Operation<Boolean> original,
            @Share("isResting") LocalBooleanRef isResting) {
        return (!isResting.get() || behavior instanceof MoveToTargetSink) && original.call(behavior, level, body, time);
    }
}
