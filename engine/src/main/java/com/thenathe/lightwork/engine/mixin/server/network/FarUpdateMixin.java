package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.FarViewers;
import com.thenathe.lightwork.engine.network.NetworkRows;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
abstract class FarUpdateMixin {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("network.far_entity_updates.left_out");
    /** One in this many updates is sent. */
    @Unique
    private static final int LIGHTWORK$ONE_IN = 3;

    @Shadow
    @Final
    private Entity entity;
    @Shadow
    @Final
    private ServerEntity.Synchronizer synchronizer;

    @Unique
    private int lightwork$update;

    /** The next update says where the mob is then, so nothing adds up. */
    @ModifyExpressionValue(method = "sendChanges", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/UpdateInterval;test(I)Z"))
    private boolean lightwork$updateLessOften(boolean isTime) {
        if (!isTime || !NetworkRows.FAR_ENTITY_UPDATES.isActive() || !(entity instanceof Mob) || !((FarViewers) synchronizer).lightwork$areAllFar()) {
            return isTime;
        }
        lightwork$update = (lightwork$update + 1) % LIGHTWORK$ONE_IN;
        if (lightwork$update != 0) {
            LIGHTWORK$LEFT_OUT.add();
        }
        return lightwork$update == 0;
    }
}
