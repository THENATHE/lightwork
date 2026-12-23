package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.world.WorldRows;
import com.thenathe.headroom.world.structure.FreeSpace;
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
    private static final Counter HEADROOM$TRIED = Counter.of("world.structures.pieces_tried");

    @Unique
    private final Map<VoxelShape, FreeSpace> headroom$spaces = new IdentityHashMap<>();
    /** The game's own shapes, only in check mode. */
    @Unique
    private final Map<VoxelShape, VoxelShape> headroom$expected = new IdentityHashMap<>();

    @WrapOperation(method = "tryPlacingChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private boolean headroom$findRoom(VoxelShape free, VoxelShape piece, BooleanOp operation, Operation<Boolean> original) {
        FreeSpace space = headroom$spaces.get(free);
        if (space == null) {
            // the shape of one whole block is shared by the entire game, so it can't stand for a space
            if (!WorldRows.STRUCTURES.isActive() || free.isEmpty() || free == Shapes.block()) {
                return original.call(free, piece, operation);
            }
            space = FreeSpace.of(free);
            headroom$spaces.put(free, space);
            if (CheckMode.isOn()) {
                headroom$expected.put(free, free);
            }
        }
        HEADROOM$TRIED.add();
        boolean isBlocked = !piece.isEmpty() && !space.hasRoomFor(piece.bounds());
        VoxelShape expected = headroom$expected.get(free);
        if (expected != null) {
            return CheckMode.compare(WorldRows.STRUCTURES, "the room for a structure's piece", isBlocked, () -> original.call(expected, piece, operation));
        }
        return isBlocked;
    }

    @WrapOperation(method = "tryPlacingChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/Shapes;joinUnoptimized(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape headroom$takeRoom(VoxelShape free, VoxelShape piece, BooleanOp operation, Operation<VoxelShape> original) {
        FreeSpace space = headroom$spaces.get(free);
        if (space == null) {
            return original.call(free, piece, operation);
        }
        if (!piece.isEmpty()) {
            space.take(piece.bounds());
        }
        headroom$expected.computeIfPresent(free, (key, expected) -> original.call(expected, piece, operation));
        return free;
    }
}
