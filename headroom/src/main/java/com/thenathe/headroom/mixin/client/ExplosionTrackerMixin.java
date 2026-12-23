package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.client.ClientRows;
import com.thenathe.headroom.client.ExplosionPicker;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.client.multiplayer.ClientExplosionTracker;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientExplosionTracker.class)
abstract class ExplosionTrackerMixin {
    @Unique
    private final ExplosionPicker headroom$picker = new ExplosionPicker();

    @Inject(method = "tick", at = @At("HEAD"))
    private void headroom$startPicking(CallbackInfo callback) {
        headroom$picker.start();
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/random/WeightedRandom;getRandomItem(Lnet/minecraft/util/RandomSource;Ljava/util/List;ILjava/util/function/ToIntFunction;)Ljava/util/Optional;"))
    private <T> Optional<T> headroom$pick(RandomSource random, List<T> explosions, int total, ToIntFunction<T> weight, Operation<Optional<T>> original) {
        return ClientRows.EXPLOSION_PARTICLES.isActive() ? headroom$picker.pick(random, explosions, total, weight)
                : original.call(random, explosions, total, weight);
    }
}
