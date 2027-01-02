package com.thenathe.lightwork.lighting.mixin.collection;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.ext.EntityRenderStateExt;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
    @Inject(
            method = "extractRenderState",
            at = @At("HEAD")
    )
    private void extractRenderState(T entity, S state, float partialTicks, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        ((EntityRenderStateExt) state).lightwork$setEntityId(entity.getId());
    }
}
