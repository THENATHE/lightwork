package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.BitSet;
import org.junit.jupiter.api.Test;

/**
 * The cut of a mesh's tops and bottoms by the camera's height never leaves out a face the vertex
 * shader would draw, and does leave out the ones it would throw away.
 */
class FacingCutsTest {
    private final TestLooks looks = new TestLooks();
    private final FarMesher mesher = new FarMesher();

    /** Land in steps with leaves hanging over it and slabs on it: tops and bottoms on many rows, whole and shaped. */
    private static TileVoxels steppedLand() {
        TileVoxels tile = TestLooks.flatLand(128, 60);
        for (int z = 0; z < TileVoxels.SIZE; z++) {
            for (int x = 0; x < TileVoxels.SIZE; x++) {
                int ground = 60 + x / 2 + (z % 5 == 0 ? 3 : 0);
                for (int y = 60; y <= ground; y++) {
                    tile.states[TileVoxels.index(x, y, z)] = y == ground ? TestLooks.GRASS : TestLooks.STONE;
                    tile.light[TileVoxels.index(x, y, z)] = 0;
                }
                if ((x + z) % 7 == 0) {
                    tile.states[TileVoxels.index(x, ground + 1, z)] = TestLooks.SLAB;
                }
                if (x % 6 == 3 && z % 6 == 3) {
                    tile.states[TileVoxels.index(x, ground + 5 + z % 4, z)] = TestLooks.LEAVES;
                }
            }
        }
        return tile;
    }

    private static EdgeTops neighboursAt(int top) {
        int[][] tops = new int[4][TileVoxels.SIZE];
        for (int[] edge : tops) {
            Arrays.fill(edge, top);
        }
        return new EdgeTops(tops);
    }

    /** The height of the plane far_land.vsh tests a top or bottom by, in blocks over the tile's lowest row. */
    private static double plane(int[] quads, int offset, int size) {
        int face = FarQuad.face(quads, offset);
        int row = FarQuad.y(quads, offset);
        if (FarQuad.detail(quads, offset)) {
            double depth = (quads[offset + 1] >>> 26 & 15) / 16.0;
            return row + (face == FarQuad.UP ? 1.0 - depth : depth);
        }
        return face == FarQuad.UP ? (row + 1) * size - FarQuad.inset(quads, offset) : row * size;
    }

    /** Checks every eye height from under the mesh to over it; returns how many quads the cuts left out in all. */
    private static long checkEveryHeight(FarMesh mesh, int size) {
        FacingCuts cuts = FacingCuts.of(mesh);
        long leftOut = 0;
        double top = (mesh.highestRow() + 3) * size;
        for (double eye = -2.0; eye < top; eye += 0.37) {
            for (int face = FarQuad.DOWN; face <= FarQuad.UP; face++) {
                assertTrue(cuts.cuts(face), "the mesher's rows are in order");
                int first = mesh.firstQuad()[face];
                int count = mesh.quadCount()[face];
                BitSet drawn = new BitSet();
                cuts.draw(face, eye, size, first, count, (from, quads) -> {
                    assertTrue(from >= first && from + quads <= first + count && quads > 0, "a part of its own bucket");
                    assertFalse(drawn.get(from, from + quads).cardinality() > 0, "no quad drawn twice");
                    drawn.set(from, from + quads);
                });
                for (int quad = first; quad < first + count; quad++) {
                    double plane = plane(mesh.quads(), quad * FarQuad.INTS, size);
                    boolean shaderDraws = face == FarQuad.UP ? plane < eye : plane > eye;
                    if (shaderDraws) {
                        assertTrue(drawn.get(quad), "a face the shader draws is left out: eye " + eye + ", plane " + plane);
                    } else if (Math.abs(plane - eye) > 1.0 + FacingCuts.MARGIN && !FarQuad.detail(mesh.quads(), quad * FarQuad.INTS)
                        && FarQuad.inset(mesh.quads(), quad * FarQuad.INTS) == 0 && mesh.quadCount()[face] > 0 && size == 1) {
                        assertFalse(drawn.get(quad), "a whole face well past the eye is still drawn: eye " + eye + ", plane " + plane);
                    }
                }
                leftOut += count - drawn.cardinality();
            }
        }
        return leftOut;
    }

    @Test
    void fullDetailLandKeepsEveryFaceTheShaderDraws() {
        FarMesh mesh = mesher.mesh(steppedLand(), neighboursAt(60), looks, false);
        assertTrue(mesh.quadCount()[FarQuad.UP] > 50 && mesh.quadCount()[FarQuad.DOWN] > 10, "tops and bottoms on many rows");
        assertTrue(checkEveryHeight(mesh, 1) > 0, "faces are left out at some height");
    }

    @Test
    void coarseTopsWithInsetsKeepEveryFaceTheShaderDraws() {
        // Level 2: voxels of four blocks, tops ending up to three blocks under their voxel's top.
        int[] quads = new int[40 * FarQuad.INTS];
        int count = 0;
        for (int row = 3; row < 23; row++) {
            for (int i = 0; i < 2; i++) {
                FarQuad.write(quads, count++ * FarQuad.INTS, i * 5, row, row % 7, FarQuad.UP, 2, 3, 0xF0, 9, 0xFFFFFF, (row + i) % 4);
            }
        }
        int[] firstQuad = new int[FarMesh.BUCKETS];
        int[] quadCount = new int[FarMesh.BUCKETS];
        quadCount[FarQuad.UP] = count;
        Arrays.fill(firstQuad, FarQuad.UP + 1, FarMesh.BUCKETS, count);
        assertTrue(checkEveryHeight(new FarMesh(quads, firstQuad, quadCount, 3, 22), 4) > 0);
    }

    @Test
    void aBucketOutOfOrderIsDrawnWhole() {
        int[] quads = new int[3 * FarQuad.INTS];
        FarQuad.write(quads, 0, 0, 9, 0, FarQuad.UP, 1, 1, 0xF0, 9, 0xFFFFFF, 0);
        FarQuad.write(quads, FarQuad.INTS, 0, 4, 0, FarQuad.UP, 1, 1, 0xF0, 9, 0xFFFFFF, 0);
        FarQuad.write(quads, 2 * FarQuad.INTS, 0, 6, 0, FarQuad.UP, 1, 1, 0xF0, 9, 0xFFFFFF, 0);
        int[] firstQuad = new int[FarMesh.BUCKETS];
        int[] quadCount = new int[FarMesh.BUCKETS];
        quadCount[FarQuad.UP] = 3;
        Arrays.fill(firstQuad, FarQuad.UP + 1, FarMesh.BUCKETS, 3);
        FacingCuts cuts = FacingCuts.of(new FarMesh(quads, firstQuad, quadCount, 4, 9));
        assertFalse(cuts.cuts(FarQuad.UP));
        int[] drawn = new int[2];
        cuts.draw(FarQuad.UP, 5.0, 1, 0, 3, (from, count) -> {
            drawn[0] = from;
            drawn[1] = count;
        });
        assertEquals(0, drawn[0]);
        assertEquals(3, drawn[1]);
    }
}
