package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.MobInstancing;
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

    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$rememberMob(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            headroom$mob = MobInstancing.onSubmit((ModelFeatureRenderer.Submit<?>) (Object) this);
        }
    }

    @Override
    public MobInstancing.@Nullable Mob headroom$mob() {
        return headroom$mob;
    }
}
