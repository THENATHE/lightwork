package com.thenathe.lightwork.mixin.hdr;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.backend.vulkan.VulkanInstance;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import java.util.Set;
import org.lwjgl.vulkan.EXTSwapchainColorspace;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Without this extension a surface never mentions its HDR formats. It only adds to that list, and the
 * instance is made before the settings could be asked twice, so it is on wherever the driver has it.
 */
@Mixin(VulkanInstance.class)
abstract class VulkanInstanceMixin {
    @Shadow
    @Final
    private Set<String> enabledExtensions;

    @ModifyReturnValue(method = "getSupportedInstanceExtensions", at = @At("RETURN"))
    private Set<String> lightwork$listHdrFormats(Set<String> available) {
        if (!SafeStart.isOn() && available.contains(EXTSwapchainColorspace.VK_EXT_SWAPCHAIN_COLOR_SPACE_EXTENSION_NAME)) {
            enabledExtensions.add(EXTSwapchainColorspace.VK_EXT_SWAPCHAIN_COLOR_SPACE_EXTENSION_NAME);
        }
        return available;
    }
}
