package com.thenathe.lightwork.engine.culling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.culling.LeafRules.Kind;
import com.thenathe.lightwork.engine.culling.LeafRules.Surroundings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LeafRulesTest {
    private static final Surroundings FOREST = (x, y, z) -> Kind.LEAVES;

    private static Surroundings except(Surroundings blocks, int x, int y, int z, Kind kind) {
        return (atX, atY, atZ) -> atX == x && atY == y && atZ == z ? kind : blocks.at(atX, atY, atZ);
    }

    @Test
    @DisplayName("None leaves everything as it is")
    void none() {
        assertFalse(LeafRules.isOpaque(LeafMode.NONE, FOREST, 0, 0, 0));
        for (Direction face : Direction.values()) {
            assertFalse(LeafRules.isHidden(LeafMode.NONE, FOREST, face));
        }
    }

    @Test
    @DisplayName("Hollow asks for two leaves behind a face and closes no holes")
    void hollow() {
        assertTrue(LeafRules.isHidden(LeafMode.HOLLOW, FOREST, Direction.EAST));
        assertFalse(LeafRules.isHidden(LeafMode.HOLLOW, except(FOREST, 2, 0, 0, Kind.OTHER), Direction.EAST));
        assertFalse(LeafRules.isHidden(LeafMode.HOLLOW, except(FOREST, 2, 0, 0, Kind.SOLID), Direction.EAST));
        assertFalse(LeafRules.isHidden(LeafMode.HOLLOW, except(FOREST, 1, 0, 0, Kind.OTHER), Direction.EAST));
        assertTrue(LeafRules.isHidden(LeafMode.HOLLOW, except(FOREST, 2, 0, 0, Kind.LOOSE_LEAVES), Direction.EAST));
        assertFalse(LeafRules.isOpaque(LeafMode.HOLLOW, FOREST, 0, 0, 0));
    }

    @Test
    @DisplayName("Solid needs all six sides, the aggressive one only four")
    void closed() {
        assertTrue(LeafRules.isOpaque(LeafMode.SOLID, FOREST, 0, 0, 0));
        assertTrue(LeafRules.isOpaque(LeafMode.SOLID, except(FOREST, 0, -1, 0, Kind.SOLID), 0, 0, 0));
        for (Direction side : Direction.values()) {
            Surroundings open = except(FOREST, side.getStepX(), side.getStepY(), side.getStepZ(), Kind.OTHER);
            assertFalse(LeafRules.isOpaque(LeafMode.SOLID, open, 0, 0, 0), side + "");
            assertEquals(side.getAxis() == Direction.Axis.Y, LeafRules.isOpaque(LeafMode.SOLID_AGGRESSIVE, open, 0, 0, 0), side + "");
        }
    }

    @Test
    @DisplayName("leaves of an unusual model stay as they are, but close in others")
    void loose() {
        for (LeafMode mode : List.of(LeafMode.SOLID, LeafMode.SOLID_AGGRESSIVE)) {
            assertFalse(LeafRules.isOpaque(mode, except(FOREST, 0, 0, 0, Kind.LOOSE_LEAVES), 0, 0, 0));
            assertTrue(LeafRules.isOpaque(mode, except(FOREST, 1, 0, 0, Kind.LOOSE_LEAVES), 0, 0, 0));
            assertFalse(LeafRules.isHidden(mode, except(FOREST, 1, 0, 0, Kind.LOOSE_LEAVES), Direction.EAST));
        }
    }

    @Test
    @DisplayName("in the solid modes, every hidden face lies against a leaf that is drawn without holes, in random crowns")
    void nothingOpens() {
        Random random = new Random(26);
        for (int round = 0; round < 400; round++) {
            Map<List<Integer>, Kind> blocks = new HashMap<>();
            Surroundings crown = (x, y, z) -> blocks.computeIfAbsent(List.of(x, y, z), key ->
                    random.nextInt(10) < 8 ? Kind.LEAVES : Kind.values()[random.nextInt(4)]);
            for (LeafMode mode : List.of(LeafMode.SOLID, LeafMode.SOLID_AGGRESSIVE)) {
                for (Direction face : Direction.values()) {
                    // the neighbour as it is drawn when it is the one in the middle
                    Surroundings fromNeighbour = (x, y, z) -> crown.at(x + face.getStepX(), y + face.getStepY(), z + face.getStepZ());
                    assertEquals(LeafRules.isOpaque(mode, fromNeighbour, 0, 0, 0), LeafRules.isHidden(mode, crown, face));
                }
            }
        }
    }

    @Test
    @DisplayName("a face depends on no block further than two away, and on the second only straight ahead")
    void reach() {
        Surroundings watched = (x, y, z) -> {
            int distance = Math.abs(x) + Math.abs(y) + Math.abs(z);
            int farthest = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
            // LeafCulling.forEachFartherSection only looks along the axes
            assertTrue(distance <= 2 && (farthest <= 1 || distance == farthest), x + " " + y + " " + z);
            return Kind.LEAVES;
        };
        for (LeafMode mode : LeafMode.values()) {
            LeafRules.isOpaque(mode, watched, 0, 0, 0);
            for (Direction face : Direction.values()) {
                LeafRules.isHidden(mode, watched, face);
            }
        }
    }
}
