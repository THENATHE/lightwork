package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.AnimationThrottle;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class EntityEventMixin {
    @ModifyExpressionValue(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundEntityEventPacket;getEntity(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;"))
    private @Nullable Entity lightwork$noteEvent(@Nullable Entity entity) {
        if (entity != null && !VulkanOnly.switchedOff()) {
            AnimationThrottle.onEvent(entity);
        }
        return entity;
    }
}
