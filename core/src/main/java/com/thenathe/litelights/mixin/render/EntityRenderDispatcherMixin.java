package com.thenathe.litelights.mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.litelights.api.EntityVisibility;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Leaves out the entities that a part of the mod hides ({@link EntityVisibility}). They are never
 * extracted, so their round shadow, their name and their draw into the mob map go with them.
 *
 * <p>Like everything else of the mod, only on Vulkan.
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @WrapMethod(method = "shouldRender")
    private <E extends Entity> boolean litelights$leaveOutHidden(E entity, Frustum frustum, double cameraX, double cameraY, double cameraZ,
        float partialTicks, Operation<Boolean> original) {
        return (VulkanOnly.switchedOff() || !EntityVisibility.isHidden(entity.getId())) && original.call(entity, frustum, cameraX, cameraY, cameraZ, partialTicks);
    }
}
