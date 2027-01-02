package com.thenathe.lightwork.engine.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FreeSpaceTest {
    private static AABB randomBox(Random random, int far, int largest) {
        int x = far + random.nextInt(-40, 40);
        int y = random.nextInt(-40, 40);
        int z = -far + random.nextInt(-40, 40);
        return new AABB(x, y, z, x + 1 + random.nextInt(largest), y + 1 + random.nextInt(largest), z + 1 + random.nextInt(largest));
    }

    @Test
    @DisplayName("every piece gets the answer the game's shapes give, near the middle of the world and at its border")
    void sameAsTheGame() {
        for (int far : new int[] {0, 29_000_000}) {
            for (int seed = 0; seed < 40; seed++) {
                Random random = new Random(seed);
                VoxelShape expected = Shapes.create(new AABB(far - 30, -30, -far - 30, far + 31, 31, -far + 31));
                if (seed % 2 == 0) {
                    expected = Shapes.join(expected, Shapes.create(randomBox(random, far, 25)), BooleanOp.ONLY_FIRST);
                }
                FreeSpace space = FreeSpace.of(expected);
                for (int piece = 0; piece < 120; piece++) {
                    AABB box = randomBox(random, far, 12);
                    boolean isBlocked = Shapes.joinIsNotEmpty(expected, Shapes.create(box.deflate(0.25)), BooleanOp.ONLY_SECOND);
                    assertEquals(!isBlocked, space.hasRoomFor(box.deflate(0.25)), "seed " + seed + ", piece " + piece);
                    if (!isBlocked) {
                        expected = Shapes.joinUnoptimized(expected, Shapes.create(box), BooleanOp.ONLY_FIRST);
                        space.take(box);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("pieces may touch each other and the edge")
    void touching() {
        FreeSpace space = FreeSpace.of(Shapes.create(new AABB(0, 0, 0, 16, 16, 16)));
        assertTrue(space.hasRoomFor(new AABB(0, 0, 0, 8, 16, 16)));
        space.take(new AABB(0, 0, 0, 8, 16, 16));
        assertTrue(space.hasRoomFor(new AABB(8, 0, 0, 16, 16, 16)));
        assertFalse(space.hasRoomFor(new AABB(7, 0, 0, 16, 16, 16)));
        assertFalse(space.hasRoomFor(new AABB(8, 0, 0, 17, 16, 16)));
    }
}
