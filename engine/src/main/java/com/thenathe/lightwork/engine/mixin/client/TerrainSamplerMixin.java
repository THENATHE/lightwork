package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.FastFiltering;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class TerrainSamplerMixin {
    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createSampler(Lcom/mojang/renderpearl/api/textures/AddressMode;Lcom/mojang/renderpearl/api/textures/AddressMode;Lcom/mojang/renderpearl/api/textures/FilterMode;Lcom/mojang/renderpearl/api/textures/FilterMode;ILjava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"))
    private GpuSampler lightwork$readOneSize(GpuDevice device, AddressMode u, AddressMode v, FilterMode min, FilterMode mag, int anisotropy, OptionalDouble maxLod,
                                            Operation<GpuSampler> original) {
        FastFiltering.makeTerrainSampler(!VulkanOnly.switchedOff());
        try {
            return original.call(device, u, v, min, mag, anisotropy, maxLod);
        } finally {
            FastFiltering.makeTerrainSampler(false);
        }
    }
}
