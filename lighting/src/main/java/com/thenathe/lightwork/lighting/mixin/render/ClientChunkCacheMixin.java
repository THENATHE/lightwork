package com.thenathe.lightwork.lighting.mixin.render;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.dynamic.DynamicLights;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
public class ClientChunkCacheMixin {
    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void lightChanged(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        if (layer == LightLayer.BLOCK && !VulkanOnly.switchedOff()) {
            DynamicLights.onBlocksChanged(pos.minBlockX(), pos.minBlockY(), pos.minBlockZ(), pos.maxBlockX(), pos.maxBlockY(), pos.maxBlockZ());
        }
    }
}
