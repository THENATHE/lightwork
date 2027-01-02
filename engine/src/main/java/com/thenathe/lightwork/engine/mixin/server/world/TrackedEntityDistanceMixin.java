package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Nobody sees a mob from further away than their own view distance. The game finds out how far the mob and all its riders
 * can be seen before it looks at that.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityDistanceMixin {
    @Unique
    private static final Counter LIGHTWORK$TOO_FAR = Counter.of("world.fast_tracking.too_far");

    @Shadow
    @Final
    private Entity entity;
    @Shadow
    @Final
    ChunkMap this$0;

    @Shadow
    public abstract void removePlayer(ServerPlayer player);

    @Shadow
    private int getEffectiveRange() {
        throw new AssertionError();
    }

    @WrapMethod(method = "updatePlayer")
    private void lightwork$leaveOutFar(ServerPlayer player, Operation<Void> original) {
        if (player == entity || !WorldRows.FAST_TRACKING.isActive()) {
            original.call(player);
            return;
        }
        double x = player.getX() - entity.getX();
        double z = player.getZ() - entity.getZ();
        double farthest = ((ChunkMapAccessor) this$0).lightwork$viewDistance(player) * 16;
        if (x * x + z * z <= farthest * farthest || Double.isNaN(x) || Double.isNaN(z)) {
            original.call(player);
            return;
        }
        if (CheckMode.isOn()) {
            double range = Math.min(getEffectiveRange(), farthest);
            if (CheckMode.compare(WorldRows.FAST_TRACKING, "whether a player sees a mob", false, () -> x * x + z * z <= range * range)) {
                original.call(player);
                return;
            }
        }
        LIGHTWORK$TOO_FAR.add();
        removePlayer(player);
    }
}
