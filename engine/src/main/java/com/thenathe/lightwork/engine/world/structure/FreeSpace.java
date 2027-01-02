package com.thenathe.lightwork.engine.world.structure;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The room a structure can still grow into: a box, less the boxes that are taken. The game keeps the same as a voxel shape
 * and rebuilds it for every piece.
 */
public final class FreeSpace {
    private final AABB bounds;
    private final List<AABB> taken = new ArrayList<>();

    private FreeSpace(AABB bounds) {
        this.bounds = bounds;
    }

    /** The shape must not be empty. */
    public static FreeSpace of(VoxelShape shape) {
        FreeSpace space = new FreeSpace(shape.bounds());
        VoxelShape holes = Shapes.join(Shapes.create(space.bounds), shape, BooleanOp.ONLY_FIRST);
        space.taken.addAll(holes.toAabbs());
        return space;
    }

    /** Whether all of the box is free. Boxes that only touch don't overlap. */
    public boolean hasRoomFor(AABB box) {
        if (box.minX < bounds.minX || box.minY < bounds.minY || box.minZ < bounds.minZ
                || box.maxX > bounds.maxX || box.maxY > bounds.maxY || box.maxZ > bounds.maxZ) {
            return false;
        }
        for (AABB other : taken) {
            if (other.intersects(box)) {
                return false;
            }
        }
        return true;
    }

    public void take(AABB box) {
        taken.add(box);
    }
}
