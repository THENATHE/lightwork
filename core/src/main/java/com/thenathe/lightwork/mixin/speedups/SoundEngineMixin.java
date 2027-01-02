package com.thenathe.lightwork.mixin.speedups;

import com.mojang.blaze3d.audio.Listener;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.ClientRows;
import com.thenathe.lightwork.speedups.SpeedUpCounters;
import com.thenathe.lightwork.speedups.StillSoundListener;
import net.minecraft.client.Camera;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips the frame's listener update while the camera hasn't moved or turned (speedups.StillSoundListener, adapted from Vectors 1.6.0, MIT). */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow
    @Final
    private Listener listener;

    @Unique
    private final StillSoundListener lightwork$stillListener = new StillSoundListener();

    @Inject(method = "updateSource", at = @At("HEAD"), cancellable = true)
    private void lightwork$skipStillListener(Camera camera, CallbackInfo callback) {
        if (VulkanOnly.switchedOff() || !camera.isInitialized()) {
            return;
        }
        boolean skip = ClientRows.STILL_SOUND_LISTENER.isActive()
            && lightwork$stillListener.unchanged(camera.position(), camera.forwardVector(), camera.upVector(), listener.getTransform());
        if (SpeedUpCounters.counting()) {
            SpeedUpCounters.listenerUpdate(skip);
        }
        if (skip) {
            callback.cancel();
        } else {
            lightwork$stillListener.handedOver(camera.position(), camera.forwardVector(), camera.upVector());
        }
    }
}
