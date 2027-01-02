package com.thenathe.vibrancyvulkanized.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ReliefBlocksTest {
    private int lookups;

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static int land(int x, int y, int z) {
        return Math.floorMod(x * 7 + y * 13 + z * 5 + (x ^ z), 4);
    }

    private int counted(int x, int y, int z) {
        lookups++;
        return land(x, y, z);
    }

    private static void assertKnown(ReliefBlocks blocks, int x, int y, int z) {
        for (int atY = y - 15; atY <= y + 15; atY++) {
            for (int atZ = z - 15; atZ <= z + 15; atZ++) {
                for (int atX = x - 15; atX <= x + 15; atX++) {
                    assertEquals(land(atX, atY, atZ), blocks.at(atX, atY, atZ), atX + " " + atY + " " + atZ);
                }
            }
        }
    }

    @Test
    void everythingInReachIsKnownWhereverTheCameraGoes() {
        var blocks = new ReliefBlocks();
        var random = new Random(4);
        int x = -3;
        int y = 60;
        int z = 5;

        for (int step = 0; step < 60; step++) {
            blocks.follow(ReliefBlocksTest::land, x, y, z);
            assertKnown(blocks, x, y, z);
            int far = step % 20 == 19 ? 500 : step % 7 == 6 ? 40 : 3;
            x += random.nextInt(-far, far + 1);
            y += random.nextInt(-far, far + 1);
            z += random.nextInt(-far, far + 1);
        }
    }

    @Test
    void onlyWhatComesIntoReachIsLookedUp() {
        var blocks = new ReliefBlocks();
        blocks.follow(this::counted, 0, 0, 0);
        assertEquals(32 * 32 * 32, lookups);
        blocks.follow(this::counted, 0, 0, 0);
        assertEquals(32 * 32 * 32, lookups);
        blocks.follow(this::counted, 1, 0, 0);
        assertEquals(32 * 32 * 33, lookups);
    }

    @Test
    void changesAreTakenOverWhereTheyAreInReach() {
        var blocks = new ReliefBlocks();
        blocks.follow((x, y, z) -> ReliefBlocks.NOTHING, 0, 0, 0);
        blocks.write(ByteBuffer.allocate(ReliefBlocks.BYTES));
        blocks.blocksChanged((x, y, z) -> ReliefBlocks.WHOLE_BLOCK, 40, 0, 0, 48, 0, 0);
        assertFalse(blocks.isChanged());
        blocks.blocksChanged((x, y, z) -> ReliefBlocks.WHOLE_BLOCK, 3, -2, 5, 3, -2, 5);
        assertTrue(blocks.isChanged());
        assertEquals(ReliefBlocks.WHOLE_BLOCK, blocks.at(3, -2, 5));
        assertEquals(ReliefBlocks.NOTHING, blocks.at(4, -2, 5));
    }

    /** {@code reliefBlock} of relief.glsl, in Java. */
    @Test
    void theShaderFindsTheSameBlocks() {
        var blocks = new ReliefBlocks();
        blocks.follow(ReliefBlocksTest::land, 100, 70, -200);
        ByteBuffer data = ByteBuffer.allocate(ReliefBlocks.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        blocks.write(data);

        for (int[] at : new int[][] {{100, 70, -200}, {90, 71, -190}, {113, 60, -213}, {85, 84, -201}}) {
            int index = (at[1] & 31) << 10 | (at[2] & 31) << 5 | at[0] & 31;
            int word = data.getInt((index >> 6) * 16 + (index >> 4 & 3) * 4);
            assertEquals(land(at[0], at[1], at[2]), word >>> (index & 15) * 2 & 3);
        }
    }

    @Test
    void groovesOnlyOpenIntoWhatHidesNothing() {
        assertEquals(ReliefBlocks.NOTHING, ReliefBlocks.of(Blocks.AIR.defaultBlockState()));
        assertEquals(ReliefBlocks.NOTHING, ReliefBlocks.of(Blocks.TORCH.defaultBlockState()));
        assertEquals(ReliefBlocks.NOTHING, ReliefBlocks.of(Blocks.SHORT_GRASS.defaultBlockState()));
        assertNotEquals(ReliefBlocks.NOTHING, ReliefBlocks.of(Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1)));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(Blocks.WATER.defaultBlockState()));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(Blocks.GLASS.defaultBlockState()));
        assertEquals(ReliefBlocks.WHOLE_BLOCK, ReliefBlocks.of(Blocks.OAK_PLANKS.defaultBlockState()));
    }

    /** An edge that something lies on is a corner. Glass lies on it too, but the edge is seen through it. */
    @Test
    void onlyAWholeUndersideClosesTheEdgeBelowIt() {
        var slab = Blocks.OAK_SLAB.defaultBlockState();
        var stairs = Blocks.OAK_STAIRS.defaultBlockState();
        assertEquals(ReliefBlocks.WHOLE_BELOW, ReliefBlocks.of(slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM)));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(slab.setValue(SlabBlock.TYPE, SlabType.TOP)));
        assertEquals(ReliefBlocks.WHOLE_BLOCK, ReliefBlocks.of(slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE)));
        assertEquals(ReliefBlocks.WHOLE_BELOW, ReliefBlocks.of(stairs.setValue(StairBlock.HALF, Half.BOTTOM)));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(stairs.setValue(StairBlock.HALF, Half.TOP)));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(Blocks.OAK_FENCE.defaultBlockState()));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(Blocks.GLASS.defaultBlockState()));
        assertEquals(ReliefBlocks.SOMETHING, ReliefBlocks.of(Blocks.OAK_LEAVES.defaultBlockState()));
    }
}
