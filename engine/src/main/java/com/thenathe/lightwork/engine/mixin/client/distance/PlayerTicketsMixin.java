package com.thenathe.lightwork.engine.mixin.client.distance;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.terrain.LongDistance;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The server counts how far each chunk is from the next player, and stops at this many. */
@Mixin(DistanceManager.class)
abstract class PlayerTicketsMixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "CONSTANT", args = "intValue=32"))
    private int lightwork$countFurther(int largest) {
        return Math.max(largest, LongDistance.MOST);
    }
}
