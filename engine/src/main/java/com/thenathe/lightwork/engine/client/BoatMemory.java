package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * What a boat found out about the water and ground around it. Every tick the game looks at each block a boat touches, and
 * fits their shapes to the boat's. For a boat that lies still among blocks that stay the same, the answer is the same too.
 */
public final class BoatMemory {
    /** The answer with the two numbers the game notes down along the way. */
    public record Reading(AbstractBoat.Status status, double waterLevel, float landFriction) {
    }

    private static final Counter REUSED = Counter.of("client.boat_cache.reused");
    private static final Counter LOOKED = Counter.of("client.boat_cache.looked");
    /** The game looks one block past the boat, and a fence reaches up out of its own block. */
    private static final double REACH = 2.0;

    private @Nullable AABB place;
    private long stamp;
    private boolean isSettled;
    private @Nullable Reading reading;

    /** The last reading if the boat and the blocks around it are as they were then. */
    public @Nullable Reading recall(AABB box) {
        if (reading == null || !box.equals(place) || stamp != BlockChanges.stamp(box.inflate(REACH))) {
            LOOKED.add();
            return null;
        }
        REUSED.add();
        return reading;
    }

    public void remember(Level level, AABB box, Reading latest) {
        long now = BlockChanges.stamp(box.inflate(REACH));
        if (!box.equals(place) || now != stamp) {
            place = box;
            stamp = now;
            isSettled = false;
            reading = null;
        } else if (!isSettled) {
            // only the second time in one place, so that a moving boat costs nothing extra
            isSettled = true;
            reading = hasShapesThatMove(level, box) ? null : latest;
        }
    }

    /** Shulker boxes and pistons change their shape without a change to their block. */
    private static boolean hasShapesThatMove(Level level, AABB box) {
        for (BlockPos pos : BlockPos.betweenClosed(box.inflate(REACH))) {
            BlockState state = level.getBlockState(pos);
            if (state.hasBlockEntity() || state.getBlock().hasDynamicShape()) {
                return true;
            }
        }
        return false;
    }
}
