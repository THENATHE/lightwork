package com.thenathe.lightwork.engine.network;

import net.minecraft.world.level.ChunkPos;

/**
 * In which order a player gets the chunks that are waiting: from near to far as always, but with those ahead of the player
 * before those behind at the same distance. The chunks right around the player come first in any case.
 *
 * @param x the chunk the player is in
 * @param aheadX which way the player looks, seen from above, as a vector with a length of 1 or of 0 for straight up or down
 */
public record ChunkOrder(int x, int z, double aheadX, double aheadZ) {
    /** Up to this distance, in chunks, the direction doesn't matter. */
    private static final int NEAR = 3;
    /** A chunk straight behind counts as this much farther away than one straight ahead. */
    private static final double BEHIND = 2;

    /** {@code yaw} is the player's, in degrees. */
    public static ChunkOrder of(ChunkPos player, float yaw) {
        double angle = Math.toRadians(yaw);
        return new ChunkOrder(player.x(), player.z(), -Math.sin(angle), Math.cos(angle));
    }

    /** Lower ones are sent first. */
    public int rank(int chunkX, int chunkZ) {
        int stepX = chunkX - x;
        int stepZ = chunkZ - z;
        int squared = stepX * stepX + stepZ * stepZ;
        if (squared <= NEAR * NEAR) {
            return squared;
        }
        double distance = Math.sqrt(squared);
        double ahead = (stepX * aheadX + stepZ * aheadZ) / distance;
        double seen = distance * (1 + (BEHIND - 1) * (1 - ahead) / 2);
        return (int) (seen * seen);
    }
}
