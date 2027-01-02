package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import com.thenathe.lightwork.engine.world.structure.FreeSpace;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game holds on to one shape for each free space, so that shape stands for the space here and is never rebuilt. One
 * placer belongs to one structure and one thread.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement$Placer")
abstract class JigsawPlacerMixin {
    @Unique
    private static final Counter LIGHTWORK$TRIED = Counter.of("world.structures.pieces_tried");

    @Unique
    private final Map<VoxelShape, FreeSpace> lightwork$spaces = new IdentityHashMap<>();
    /** The game's own shapes, only in check mode. */
    @Unique
    private final Map<VoxelShape, VoxelShape> lightwork$expected = new IdentityHashMap<>();

    @WrapOperation(method = "tryPlacingChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private boolean lightwork$findRoom(VoxelShape free, VoxelShape piece, BooleanOp operation, Operation<Boolean> original) {
        FreeSpace space = lightwork$spaces.get(free);
        if (space == null) {
            // the shape of one whole block is shared by the entire game, so it can't stand for a space
            if (!WorldRows.STRUCTURES.isActive() || free.isEmpty() || free == Shapes.block()) {
                return original.call(free, piece, operation);
            }
            space = FreeSpace.of(free);
            lightwork$spaces.put(free, space);
            if (CheckMode.isOn()) {
                lightwork$expected.put(free, free);
            }
        }
        LIGHTWORK$TRIED.add();
        boolean isBlocked = !piece.isEmpty() && !space.hasRoomFor(piece.bounds());
        VoxelShape expected = lightwork$expected.get(free);
        if (expected != null) {
            return CheckMode.compare(WorldRows.STRUCTURES, "the room for a structure's piece", isBlocked, () -> original.call(expected, piece, operation));
        }
        return isBlocked;
    }

    @WrapOperation(method = "tryPlacingChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/Shapes;joinUnoptimized(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape lightwork$takeRoom(VoxelShape free, VoxelShape piece, BooleanOp operation, Operation<VoxelShape> original) {
        FreeSpace space = lightwork$spaces.get(free);
        if (space == null) {
            return original.call(free, piece, operation);
        }
        if (!piece.isEmpty()) {
            space.take(piece.bounds());
        }
        lightwork$expected.computeIfPresent(free, (key, expected) -> original.call(expected, piece, operation));
        return free;
    }
}
