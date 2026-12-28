package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.litelights.api.ModelShapes;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelFeatureRenderer.Submit.class)
abstract class PosedSubmitMixin implements MobInstancing.Submit {
    @Unique
    private MobInstancing.@Nullable Mob headroom$mob;

    @Unique
    private ModelShapes.@Nullable Thick headroom$shape;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$rememberMob(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            ModelFeatureRenderer.Submit<?> submit = (ModelFeatureRenderer.Submit<?>) (Object) this;
            headroom$shape = ModelShapes.submitted(submit.renderType());
            headroom$mob = MobInstancing.onSubmit(submit, headroom$shape);
        }
    }

    @Override
    public MobInstancing.@Nullable Mob headroom$mob() {
        return headroom$mob;
    }

    @Override
    public ModelShapes.@Nullable Thick headroom$shape() {
        return headroom$shape;
    }
}
