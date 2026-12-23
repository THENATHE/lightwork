package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.thenathe.headroom.client.ExplosionSounds;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class ExplosionPacketMixin {
    @Unique
    private final ExplosionSounds headroom$sounds = new ExplosionSounds();

    @WrapWithCondition(method = "lambda$handleExplosion$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
    private boolean headroom$capSounds(ClientLevel level, double x, double y, double z, SoundEvent sound, SoundSource source, float volume,
                                       float pitch, boolean isDelayed) {
        return VulkanOnly.switchedOff() || headroom$sounds.isHeard(level.getGameTime());
    }
}
