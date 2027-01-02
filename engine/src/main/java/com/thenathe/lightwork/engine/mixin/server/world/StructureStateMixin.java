package com.thenathe.lightwork.engine.mixin.server.world;

import com.google.common.base.Suppliers;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.world.WorldRows;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Where the strongholds are comes from the seed alone, so it is the same whenever it is worked out. */
@Mixin(ChunkGeneratorStructureState.class)
abstract class StructureStateMixin {
    @Unique
    private final Map<ConcentricRingsStructurePlacement, Supplier<CompletableFuture<List<ChunkPos>>>> lightwork$rings = new ConcurrentHashMap<>();

    @WrapOperation(method = "lambda$generatePositions$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;generateRingPositions(Lnet/minecraft/core/Holder;Lnet/minecraft/world/level/levelgen/structure/placement/ConcentricRingsStructurePlacement;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<List<ChunkPos>> lightwork$waitForNeed(ChunkGeneratorStructureState state, Holder<StructureSet> structures,
            ConcentricRingsStructurePlacement placement, Operation<CompletableFuture<List<ChunkPos>>> original) {
        if (!WorldRows.STRUCTURES.isActive()) {
            return original.call(state, structures, placement);
        }
        lightwork$rings.put(placement, Suppliers.memoize(() -> original.call(state, structures, placement)));
        return null;
    }

    @ModifyExpressionValue(method = "getRingPositionsFor", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object lightwork$workOutRings(Object positions, @Local(argsOnly = true) ConcentricRingsStructurePlacement placement) {
        if (positions != null) {
            return positions;
        }
        Supplier<CompletableFuture<List<ChunkPos>>> rings = lightwork$rings.get(placement);
        return rings == null ? null : rings.get();
    }
}
