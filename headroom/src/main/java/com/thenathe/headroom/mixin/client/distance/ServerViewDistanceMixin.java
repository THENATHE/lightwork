package com.thenathe.headroom.mixin.client.distance;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.headroom.terrain.LongDistance;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** For the server within the game only, as this isn't loaded on others. */
@Mixin(ChunkMap.class)
abstract class ServerViewDistanceMixin {
    @ModifyExpressionValue(method = "setServerViewDistance", at = @At(value = "CONSTANT", args = "intValue=32"))
    private int headroom$sendFurther(int largest) {
        return Math.max(largest, LongDistance.MOST);
    }
}
