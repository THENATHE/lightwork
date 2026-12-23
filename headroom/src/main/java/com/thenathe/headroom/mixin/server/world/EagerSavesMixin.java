package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.headroom.world.WorldRows;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Chunks over the limit stay on the game's list and are saved in one of the next ticks. */
@Mixin(ChunkMap.class)
abstract class EagerSavesMixin {
    @Unique
    private static final int HEADROOM$MOST_IN_A_TICK = 4;

    @ModifyExpressionValue(method = "saveChunksEagerly", at = @At(value = "CONSTANT", args = "intValue=20"))
    private int headroom$saveFewer(int most) {
        return WorldRows.EAGER_SAVE_CAP.isActive() ? Math.min(most, HEADROOM$MOST_IN_A_TICK) : most;
    }
}
