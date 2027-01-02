package com.thenathe.lightwork.engine.mixin.client.distance;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.terrain.LongDistance;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** For the server within the game only, as this isn't loaded on others. */
@Mixin(ChunkMap.class)
abstract class ServerViewDistanceMixin {
    @ModifyExpressionValue(method = "setServerViewDistance", at = @At(value = "CONSTANT", args = "intValue=32"))
    private int lightwork$sendFurther(int largest) {
        return Math.max(largest, LongDistance.MOST);
    }
}
