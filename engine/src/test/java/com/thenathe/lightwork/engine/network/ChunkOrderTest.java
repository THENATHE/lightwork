package com.thenathe.lightwork.engine.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChunkOrderTest {
    private static final ChunkPos PLAYER = new ChunkPos(100, -40);

    @Test
    @DisplayName("chunks ahead come before those behind, and nearer before farther in one direction")
    void looksAhead() {
        // a yaw of 0 looks along z, and one of 90 against x
        ChunkOrder south = ChunkOrder.of(PLAYER, 0);
        assertTrue(south.rank(100, -30) < south.rank(110, -40));
        assertTrue(south.rank(110, -40) < south.rank(100, -50));
        assertTrue(south.rank(100, -30) < south.rank(100, -29));
        ChunkOrder west = ChunkOrder.of(PLAYER, 90);
        assertTrue(west.rank(90, -40) < west.rank(110, -40));
    }

    @Test
    @DisplayName("the chunks around the player come first, whichever way the player looks")
    void keepsNearFirst() {
        for (float yaw = -180; yaw <= 180; yaw += 30) {
            ChunkOrder order = ChunkOrder.of(PLAYER, yaw);
            assertEquals(0, order.rank(100, -40));
            assertEquals(9, order.rank(103, -40));
            List<int[]> chunks = new ArrayList<>();
            for (int x = 90; x <= 110; x++) {
                for (int z = -50; z <= -30; z++) {
                    chunks.add(new int[] {x, z});
                }
            }
            chunks.sort(Comparator.comparingInt(chunk -> order.rank(chunk[0], chunk[1])));
            for (int[] chunk : chunks.subList(0, 29)) {
                assertTrue(PLAYER.distanceSquared(new ChunkPos(chunk[0], chunk[1])) <= 9);
            }
        }
    }
}
