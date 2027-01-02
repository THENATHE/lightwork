package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.api.ModelShapes;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.MobInstancing;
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
    private MobInstancing.@Nullable Mob lightwork$mob;

    @Unique
    private ModelShapes.@Nullable Thick lightwork$instanceShape;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void lightwork$rememberMob(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            ModelFeatureRenderer.Submit<?> submit = (ModelFeatureRenderer.Submit<?>) (Object) this;
            lightwork$instanceShape = ModelShapes.submitted(submit.renderType());
            lightwork$mob = MobInstancing.onSubmit(submit, lightwork$instanceShape);
        }
    }

    @Override
    public MobInstancing.@Nullable Mob lightwork$mob() {
        return lightwork$mob;
    }

    @Override
    public ModelShapes.@Nullable Thick lightwork$instanceShape() {
        return lightwork$instanceShape;
    }
}
