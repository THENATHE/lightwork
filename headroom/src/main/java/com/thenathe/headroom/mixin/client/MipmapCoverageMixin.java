package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.headroom.client.AlphaCoverage;
import com.thenathe.headroom.client.StartupRows;
import com.thenathe.headroom.core.CheckMode;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MipmapGenerator.class)
abstract class MipmapCoverageMixin {
    @WrapMethod(method = "alphaTestCoverage")
    private static float headroom$measureQuickly(NativeImage image, float limit, float scale, Operation<Float> original) {
        if (!StartupRows.MIPMAPS.isActive()) {
            return original.call(image, limit, scale);
        }
        float coverage = AlphaCoverage.measure(image, limit, scale);
        return CheckMode.isOn() ? CheckMode.compare(StartupRows.MIPMAPS, "how solid a texture is", coverage, () -> original.call(image, limit, scale)) : coverage;
    }
}
