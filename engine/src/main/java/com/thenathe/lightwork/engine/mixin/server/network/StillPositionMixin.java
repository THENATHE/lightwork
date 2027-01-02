package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.network.EntityNews;
import com.thenathe.lightwork.engine.network.NetworkRows;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
abstract class StillPositionMixin {
    @Shadow
    @Final
    private Entity entity;

    /** Every how many ticks a position is sent though it is the same. The full one the game sends now and then stays. */
    @ModifyExpressionValue(method = "sendChanges", at = @At(value = "CONSTANT", args = "intValue=60"))
    private int lightwork$leaveOutSamePosition(int ticks) {
        return NetworkRows.STILL_POSITIONS.isActive() && EntityNews.staysWhereItWasSent(entity) ? Integer.MAX_VALUE : ticks;
    }
}
