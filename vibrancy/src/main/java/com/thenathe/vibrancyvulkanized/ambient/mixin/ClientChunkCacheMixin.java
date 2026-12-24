package com.thenathe.vibrancyvulkanized.ambient.mixin;

import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.ambient.AmbientLight;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
    /** The light of blocks is worked out from the blocks, so only that of the sky is read from the level. */
    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void onSkyLightChanged(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        if (VulkanOnly.switchedOff() || layer != LightLayer.SKY) {
            return;
        }

        AmbientLight.sectionChanged(pos.x(), pos.y(), pos.z());
    }
}
