package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.world.WorldRows;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only which variant of a sound is played comes from this. Two threads at once would at worst get the same variant. */
@Mixin(Level.class)
abstract class SoundSeedMixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;createThreadSafe()Lnet/minecraft/util/RandomSource;"))
    private RandomSource lightwork$useOneThread(RandomSource random) {
        return WorldRows.PLAIN_RANDOM.isActive() ? new SingleThreadedRandomSource(random.nextLong()) : random;
    }
}
