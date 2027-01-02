package com.thenathe.lightwork.lighting.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class SpriteEdgesTest {
    private static final Identifier BOARDS = Identifier.withDefaultNamespace("block/boards");
    private static final Identifier ENDS = Identifier.withDefaultNamespace("block/ends");
    private static final int ALL = SpriteEdges.WHOLE_FACE | SpriteEdges.UPRIGHT_EDGES | SpriteEdges.ALL_EDGES;

    /** Corners of a face as the game has them on a plain cube, the sprite turned to the right by quarters or mirrored. */
    private static SpriteEdges.Side face(Direction direction, Identifier sprite, int turns, boolean isMirrored) {
        var corners = new float[4][];

        for (int i = 0; i < 4; i++) {
            float u = i >> 1;
            float v = i & 1;
            float[] place = switch (direction) {
                case UP -> new float[] {u, 1, v};
                case DOWN -> new float[] {u, 0, 1 - v};
                case NORTH -> new float[] {1 - u, 1 - v, 0};
                case SOUTH -> new float[] {u, 1 - v, 1};
                case WEST -> new float[] {0, 1 - v, u};
                case EAST -> new float[] {1, 1 - v, 1 - u};
            };
            float inU = isMirrored ? 1 - u : u;
            float inV = v;

            for (int turn = 0; turn < turns; turn++) {
                float old = inU;
                inU = inV;
                inV = 1 - old;
            }

            corners[i] = new float[] {place[0], place[1], place[2], inU, inV};
        }

        return SpriteEdges.side(direction, sprite, corners);
    }

    private static SpriteEdges.Side[] cube(Identifier sides, Identifier ends, int turnsOfEnds, boolean isMirrored) {
        var cube = new SpriteEdges.Side[6];

        for (Direction direction : Direction.values()) {
            boolean isEnd = direction.getAxis().isVertical();
            cube[direction.ordinal()] = face(direction, isEnd ? ends : sides, isEnd ? turnsOfEnds : 0, isMirrored);
        }

        return cube;
    }

    @Test
    void aPlainCubeGoesOnAroundAllEdges() {
        assertEquals(ALL, SpriteEdges.of(BOARDS, cube(BOARDS, BOARDS, 0, false)));
    }

    @Test
    void aLogGoesOnAroundItsUprightEdges() {
        var log = cube(BOARDS, ENDS, 0, false);
        assertEquals(SpriteEdges.WHOLE_FACE | SpriteEdges.UPRIGHT_EDGES, SpriteEdges.of(BOARDS, log));
        assertEquals(SpriteEdges.WHOLE_FACE, SpriteEdges.of(ENDS, log));
    }

    @Test
    void mirroredAndTurnedVariantsKeepWhatTheyShare() {
        Map<Identifier, Integer> edges = new HashMap<>();
        SpriteEdges.add(edges, List.of(cube(BOARDS, BOARDS, 0, false), cube(BOARDS, BOARDS, 0, true), cube(BOARDS, BOARDS, 2, false)));
        assertEquals(SpriteEdges.WHOLE_FACE | SpriteEdges.UPRIGHT_EDGES, edges.get(BOARDS));
    }

    @Test
    void sidesThatAreTurnedOrMirroredAloneEndAtTheEdge() {
        var turned = cube(BOARDS, BOARDS, 0, false);
        turned[Direction.EAST.ordinal()] = face(Direction.EAST, BOARDS, 1, false);
        assertEquals(SpriteEdges.WHOLE_FACE, SpriteEdges.of(BOARDS, turned));

        var mirrored = cube(BOARDS, BOARDS, 0, false);
        mirrored[Direction.NORTH.ordinal()] = face(Direction.NORTH, BOARDS, 0, true);
        assertEquals(SpriteEdges.WHOLE_FACE, SpriteEdges.of(BOARDS, mirrored));
    }

    @Test
    void whatIsTrueInOneBlockIsNotTakenBackByAnother() {
        Map<Identifier, Integer> edges = new HashMap<>();
        SpriteEdges.add(edges, List.<SpriteEdges.Side[]>of(cube(BOARDS, BOARDS, 0, false)));
        SpriteEdges.add(edges, List.<SpriteEdges.Side[]>of(cube(ENDS, BOARDS, 0, false)));
        assertEquals(ALL, edges.get(BOARDS));
    }

    @Test
    void aPartOfAFaceIsNoSide() {
        assertNull(SpriteEdges.side(Direction.UP, BOARDS, new float[][] {{0, 1, 0, 0, 0}, {0, 1, 0.5F, 0, 0.5F}, {1, 1, 0, 1, 0}, {1, 1, 0.5F, 1, 0.5F}}));
        assertNull(SpriteEdges.side(Direction.UP, BOARDS, new float[][] {{0, 1, 0, 0, 0}, {0, 1, 0, 0, 0}, {1, 1, 0, 1, 0}, {1, 1, 1, 1, 1}}));
    }
}
