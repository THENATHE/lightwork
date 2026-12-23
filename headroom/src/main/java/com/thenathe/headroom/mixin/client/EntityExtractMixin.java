package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.TinyLayers;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelExtractor.class)
abstract class EntityExtractMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void headroom$decideDetail(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> callback) {
        if (!VulkanOnly.switchedOff()) {
            TinyLayers.decide(entity, callback.getReturnValue());
        }
    }
}
