package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.AnimationThrottle;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelExtractor.class)
abstract class PoseDecisionMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void headroom$decidePose(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> callback) {
        if (!VulkanOnly.switchedOff()) {
            AnimationThrottle.decide(entity, callback.getReturnValue());
        }
    }
}
