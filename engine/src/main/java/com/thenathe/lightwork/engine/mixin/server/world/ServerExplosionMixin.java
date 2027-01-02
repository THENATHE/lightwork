package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.world.BlastBlocks;
import com.thenathe.lightwork.engine.world.WorldRows;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ServerExplosion;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin implements Explosion {
    @Shadow
    @Final
    private ServerLevel level;
    @Shadow
    @Final
    private ExplosionDamageCalculator damageCalculator;

    /** The numbers the game's own search gets to see in check mode, so that the world's are only drawn once. */
    @Unique
    private float @Nullable [] lightwork$drawn;
    @Unique
    private int lightwork$nextDrawn;

    @WrapMethod(method = "calculateExplodedPositions")
    private List<BlockPos> lightwork$lookOnce(Operation<List<BlockPos>> original) {
        if (!WorldRows.BLAST_BLOCKS.isActive() || !BlastBlocks.canFind(damageCalculator, radius())) {
            return original.call();
        }
        if (!CheckMode.isOn()) {
            return BlastBlocks.find(level, this, damageCalculator, null);
        }
        float[] drawn = new float[BlastBlocks.RAYS];
        List<BlockPos> found = BlastBlocks.find(level, this, damageCalculator, drawn);
        return CheckMode.compare(WorldRows.BLAST_BLOCKS, "the blocks of an explosion and their order", found, () -> {
            lightwork$drawn = drawn;
            lightwork$nextDrawn = 0;
            try {
                return original.call();
            } finally {
                lightwork$drawn = null;
            }
        });
    }

    @WrapOperation(method = "calculateExplodedPositions", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextFloat()F"))
    private float lightwork$drawAgain(RandomSource random, Operation<Float> original) {
        return lightwork$drawn == null ? original.call(random) : lightwork$drawn[lightwork$nextDrawn++];
    }
}
