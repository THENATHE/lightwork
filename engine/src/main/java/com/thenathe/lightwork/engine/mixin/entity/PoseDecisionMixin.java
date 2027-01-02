package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.AnimationThrottle;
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
    private void lightwork$decidePose(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> callback) {
        if (!VulkanOnly.switchedOff()) {
            AnimationThrottle.decide(entity, callback.getReturnValue());
        }
    }
}
