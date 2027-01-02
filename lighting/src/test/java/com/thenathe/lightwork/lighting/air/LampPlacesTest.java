package com.thenathe.lightwork.lighting.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.render.SubtleLightFalloff;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LampPlacesTest {
    private static final BlockLightType.Subtle.Info INFO = new BlockLightType.Subtle.Info(-1, 1F, 0F, SubtleLightFalloff.CENTERED);

    private final Map<BlockState, BlockLightType.Subtle.Info> before = BlockLightType.Subtle.registry;
    private final Map<BlockState, BlockLightType.Raytraced.Info> lampsBefore = BlockLightType.Raytraced.registry;

    @BeforeAll
    static void bootStrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Other tests load lamps of their own. */
    @BeforeEach
    void withoutLamps() {
        BlockLightType.Subtle.registry = Map.of();
        BlockLightType.Raytraced.registry = Map.of();
    }

    @AfterEach
    void putBack() {
        BlockLightType.Subtle.registry = before;
        BlockLightType.Raytraced.registry = lampsBefore;
    }

    private static LampPlaces find(BlockState[] blocks) {
        LampPlaces.Finder finder = new LampPlaces.Finder((x, y, z) -> blocks[x << 8 | y << 4 | z]);
        // the order that the air of a section is read in
        SectionAir.of((x, y, z) -> !finder.get(x, y, z).isAir());
        return finder.found();
    }

    private static List<Integer> all(LampPlaces places) {
        List<Integer> found = new ArrayList<>();

        for (int index = places.next(0); index >= 0; index = places.next(index + 1)) {
            found.add(index);
        }

        return found;
    }

    @Test
    @DisplayName("finds the same lamps as looking at every block, in the same order")
    void sameAsEveryBlock() {
        BlockState lamp = Blocks.GLOWSTONE.defaultBlockState();
        BlockState other = Blocks.SHROOMLIGHT.defaultBlockState();
        BlockLightType.Subtle.registry = Map.of(lamp, INFO, other, INFO);
        BlockState[] kinds = {Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), lamp, other};
        Random random = new Random(5);

        for (int trial = 0; trial < 50; trial++) {
            BlockState[] blocks = new BlockState[LampPlaces.BLOCKS];
            List<Integer> expected = new ArrayList<>();

            for (int index = 0; index < blocks.length; index++) {
                // runs of the same block, as in the world, and both ends of a section
                boolean isNew = index == 0 || random.nextInt(4) == 0;
                blocks[index] = isNew ? kinds[random.nextInt(trial % 5 == 0 ? 2 : kinds.length)] : blocks[index - 1];

                if (BlockLightType.Subtle.registry.containsKey(blocks[index])) {
                    expected.add(index);
                }
            }

            assertEquals(expected, all(find(blocks)));
        }

        BlockState[] last = new BlockState[LampPlaces.BLOCKS];
        Arrays.fill(last, Blocks.STONE.defaultBlockState());
        last[LampPlaces.BLOCKS - 1] = lamp;
        LampPlaces places = find(last);
        assertEquals(List.of(LampPlaces.BLOCKS - 1), all(places));
        int index = places.next(0);
        assertEquals(List.of(15, 15, 15), List.of(LampPlaces.x(index), LampPlaces.y(index), LampPlaces.z(index)));
    }

    @Test
    @DisplayName("places found with other resource packs no longer count")
    void otherKinds() {
        BlockState[] blocks = new BlockState[LampPlaces.BLOCKS];
        Arrays.fill(blocks, Blocks.STONE.defaultBlockState());
        LampPlaces places = find(blocks);
        assertTrue(places.isCurrent());
        assertEquals(-1, places.next(0));

        BlockLightType.Subtle.registry = Map.of(Blocks.STONE.defaultBlockState(), INFO);
        assertFalse(places.isCurrent());
        assertTrue(LampPlaces.NONE.isCurrent(), "a section without blocks has no lamps whatever counts as one");
    }
}
