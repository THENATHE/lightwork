package com.thenathe.lightwork.engine.mixin.client.distance;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.terrain.LongDistance;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Chunks wait to be loaded in one queue for each distance, and there have to be enough of those. */
@Mixin(ChunkTaskPriorityQueue.class)
abstract class TaskPrioritiesMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ChunkLevel;MAX_LEVEL:I"))
    private static int lightwork$addQueues(int highestLevel) {
        // a chunk that is too far away is at the level after the last
        return Math.max(highestLevel, LongDistance.MOST + 2);
    }
}
