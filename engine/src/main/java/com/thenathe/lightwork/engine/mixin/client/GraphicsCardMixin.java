package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanPhysicalDevice;
import com.thenathe.lightwork.engine.client.GraphicsCards;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanBackend.class)
abstract class GraphicsCardMixin {
    @WrapOperation(method = "findPhysicalDevice", at = @At(value = "NEW", target = "(JLorg/lwjgl/vulkan/VkInstance;)Lorg/lwjgl/vulkan/VkPhysicalDevice;"))
    private static VkPhysicalDevice lightwork$noteCard(long handle, VkInstance instance, Operation<VkPhysicalDevice> original,
                                                      @Share("cards") LocalRef<List<GraphicsCards.Card>> cards) {
        VkPhysicalDevice card = original.call(handle, instance);
        if (cards.get() == null) {
            cards.set(new ArrayList<>());
        }
        cards.get().add(new GraphicsCards.Card(getDeviceName(card), isDeviceDiscrete(card)));
        return card;
    }

    @WrapOperation(method = "findPhysicalDevice", at = @At(value = "NEW",
            target = "(Lorg/lwjgl/vulkan/VkPhysicalDevice;)Lcom/mojang/renderpearl/backend/vulkan/VulkanPhysicalDevice;"))
    private static VulkanPhysicalDevice lightwork$noteChoice(VkPhysicalDevice card, Operation<VulkanPhysicalDevice> original,
                                                            @Share("cards") LocalRef<List<GraphicsCards.Card>> cards) {
        GraphicsCards.chosen(cards.get(), getDeviceName(card));
        return original.call(card);
    }

    @Shadow
    private static String getDeviceName(VkPhysicalDevice card) {
        throw new AssertionError();
    }

    @Shadow
    private static boolean isDeviceDiscrete(VkPhysicalDevice card) {
        throw new AssertionError();
    }
}
