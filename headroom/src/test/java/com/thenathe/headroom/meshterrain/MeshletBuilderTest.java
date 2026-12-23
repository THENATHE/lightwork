package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.api.MovingTextures;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MeshletBuilderTest {
    /** Sodium's steps for a position: 20 bits for the 32 blocks from 8 below the section's corner. */
    private static final double STEP = 32.0 / (1 << 20);
    private static final MovingTextures.Grid STILL = new MovingTextures.Grid(1, 1, new byte[1]);

    private static void putCorner(ByteBuffer mesh, double[] corner) {
        int coarse = 0;
        int fine = 0;
        for (int axis = 0; axis < 3; axis++) {
            int steps = (int) Math.round((corner[axis] + 8) / STEP);
            coarse |= steps >>> 10 << axis * 10;
            fine |= (steps & 0x3FF) << axis * 10;
        }
        mesh.putInt(coarse).putInt(fine).putInt(-1).putInt(0).putInt(0);
    }

    private static ByteBuffer mesh(double[]... corners) {
        ByteBuffer mesh = ByteBuffer.allocateDirect(corners.length * MeshletBuilder.VERTEX_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (double[] corner : corners) {
            putCorner(mesh, corner);
        }
        return mesh.flip();
    }

    /** Any four corners in the section and up to a block around it, so the two triangles of a face need not be flat together. */
    private static double[][] randomCorners(Random random, int quads) {
        double[][] corners = new double[quads * 4][3];
        for (int quad = 0; quad < quads; quad++) {
            double[] place = {random.nextDouble(-1, 16), random.nextDouble(-1, 16), random.nextDouble(-1, 16)};
            for (int i = 0; i < 4; i++) {
                for (int axis = 0; axis < 3; axis++) {
                    corners[quad * 4 + i][axis] = place[axis] + random.nextDouble();
                }
            }
        }
        return corners;
    }

    /** {@code count} faces of one block each that look up, in rows of 16. */
    private static double[][] floor(int count) {
        double[][] corners = new double[count * 4][];
        for (int quad = 0; quad < count; quad++) {
            double x = quad % 16;
            double z = quad / 16;
            corners[quad * 4] = new double[] {x, 1, z};
            corners[quad * 4 + 1] = new double[] {x, 1, z + 1};
            corners[quad * 4 + 2] = new double[] {x + 1, 1, z + 1};
            corners[quad * 4 + 3] = new double[] {x + 1, 1, z};
        }
        return corners;
    }

    private static int firstQuad(Meshlets meshlets, int meshlet) {
        return meshlets.words()[meshlet * MeshletBuilder.WORDS + 4] & 0xFFFFFF;
    }

    private static int quadCount(Meshlets meshlets, int meshlet) {
        return (meshlets.words()[meshlet * MeshletBuilder.WORDS + 4] >>> 24 & 31) + 1;
    }

    private static double[] cone(Meshlets meshlets, int meshlet) {
        int packed = meshlets.words()[meshlet * MeshletBuilder.WORDS + 3];
        return new double[] {(byte) packed / 127.0, (byte) (packed >> 8) / 127.0, (byte) (packed >> 16) / 127.0, (byte) (packed >> 24) / 127.0};
    }

    private static double[] normal(double[] a, double[] b, double[] c) {
        double[] u = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        double[] v = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
        double[] normal = {u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]};
        double length = Math.sqrt(dot(normal, normal));
        return new double[] {normal[0] / length, normal[1] / length, normal[2] / length};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    @Test
    @DisplayName("every face is in exactly one meshlet, in the order of the mesh, and none has faces of two segments")
    void holdsEveryFaceOnce() {
        Random random = new Random(13);
        for (int round = 0; round < 200; round++) {
            int[] segments = new int[random.nextInt(1, 8) * 2];
            int quads = 0;
            for (int i = 0; i < segments.length; i += 2) {
                int inSegment = random.nextInt(1, 100);
                segments[i] = inSegment * 4;
                segments[i + 1] = i / 2;
                quads += inSegment;
            }
            Meshlets meshlets = MeshletBuilder.build(mesh(randomCorners(random, quads)), segments, STILL);
            assertEquals(quads, meshlets.quadCount());

            int next = 0;
            int segment = 0;
            int segmentEnd = segments[0] / 4;
            for (int i = 0; i < meshlets.count(); i++) {
                assertEquals(next, firstQuad(meshlets, i));
                assertTrue(quadCount(meshlets, i) <= MeshletBuilder.QUADS);
                next += quadCount(meshlets, i);
                assertTrue(next <= segmentEnd, "a meshlet goes past its segment");
                if (next == segmentEnd && next < quads) {
                    segment += 2;
                    segmentEnd += segments[segment] / 4;
                }
            }
            assertEquals(quads, next);
        }
    }

    @Test
    @DisplayName("the box has all corners in it and is no more than a step larger")
    void boxFits() {
        double boxStep = STEP * 16;
        Random random = new Random(26);
        double[][] corners = randomCorners(random, 500);
        Meshlets meshlets = MeshletBuilder.build(mesh(corners), new int[] {2000, 6}, STILL);
        for (int i = 0; i < meshlets.count(); i++) {
            int first = i * MeshletBuilder.WORDS;
            int[] words = meshlets.words();
            int[] low = {words[first] & 0xFFFF, words[first] >>> 16, words[first + 1] & 0xFFFF};
            int[] high = {words[first + 1] >>> 16, words[first + 2] & 0xFFFF, words[first + 2] >>> 16};
            for (int axis = 0; axis < 3; axis++) {
                double lowest = 100;
                double highest = -100;
                for (int corner = firstQuad(meshlets, i) * 4; corner < (firstQuad(meshlets, i) + quadCount(meshlets, i)) * 4; corner++) {
                    // as Sodium stores it
                    double place = Math.round((corners[corner][axis] + 8) / STEP) * STEP - 8;
                    lowest = Math.min(lowest, place);
                    highest = Math.max(highest, place);
                }
                double boxLow = low[axis] * boxStep - 8;
                double boxHigh = (high[axis] + 1) * boxStep - 8;
                assertTrue(boxLow <= lowest && lowest < boxLow + boxStep, lowest + " is not at the lower end " + boxLow);
                assertTrue(boxHigh >= highest && highest >= boxHigh - boxStep, highest + " is not at the upper end " + boxHigh);
            }
        }
    }

    @Test
    @DisplayName("the cone holds the normals of both triangles of every face, or there is none")
    void coneHoldsNormals() {
        Random random = new Random(5);
        int cones = 0;
        for (int round = 0; round < 2000; round++) {
            // a few leaning faces, some of them bent
            double[][] corners = floor(random.nextInt(1, 6));
            double height = random.nextDouble(1.5);
            for (double[] corner : corners) {
                corner[1] += random.nextDouble() * height;
            }
            Meshlets meshlets = MeshletBuilder.build(mesh(corners), new int[] {corners.length, 6}, STILL);
            double[] cone = cone(meshlets, 0);
            if (cone[3] == 1) {
                continue;
            }
            cones++;
            double flattest = Math.sqrt(1 - cone[3] * cone[3]) * Math.sqrt(dot(cone, cone));
            for (int quad = 0; quad < corners.length; quad += 4) {
                assertTrue(dot(cone, normal(corners[quad], corners[quad + 1], corners[quad + 2])) >= flattest - 1.0e-3);
                assertTrue(dot(cone, normal(corners[quad + 2], corners[quad + 3], corners[quad])) >= flattest - 1.0e-3);
            }
        }
        assertTrue(cones > 1000, "only " + cones + " had a cone");
    }

    @Test
    @DisplayName("flat ground has the narrowest cone, and faces that look opposite ways have none")
    void conesOfSimpleShapes() {
        Meshlets floor = MeshletBuilder.build(mesh(floor(40)), new int[] {160, 1}, STILL);
        assertEquals(2, floor.count());
        assertArrayEquals(new double[] {0, 1, 0, 0}, cone(floor, 0));

        double[][] bothSides = floor(2);
        double[] second = bothSides[5];
        bothSides[5] = bothSides[7];
        bothSides[7] = second;
        assertEquals(1, cone(MeshletBuilder.build(mesh(bothSides), new int[] {8, 6}, STILL), 0)[3]);

        double[] point = {3, 3, 3};
        assertEquals(1, cone(MeshletBuilder.build(mesh(point, point, point, point), new int[] {4, 6}, STILL), 0)[3]);
    }

    @Test
    @DisplayName("an empty mesh has no meshlets, and one that isn't what its segments say is an error")
    void checksItsInput() {
        assertEquals(0, MeshletBuilder.build(mesh(), new int[0], STILL).count());
        assertThrows(IllegalArgumentException.class, () -> MeshletBuilder.build(mesh(floor(3)), new int[] {8, 1}, STILL));
        ByteBuffer cutOff = mesh(floor(3));
        cutOff.limit(cutOff.limit() - 4);
        assertThrows(IllegalArgumentException.class, () -> MeshletBuilder.build(cutOff, new int[] {12, 1}, STILL));
    }

    private static int motion(Meshlets meshlets, int meshlet) {
        return meshlets.words()[meshlet * MeshletBuilder.WORDS + 4] >>> 29;
    }

    /** Gives all faces of the mesh one texture, of which this is the corner nearest to 0. */
    private static void putTexture(ByteBuffer mesh, int firstQuad, int quads, double u, double v, double size) {
        for (int i = firstQuad * 4; i < (firstQuad + quads) * 4; i++) {
            int corner = i & 3;
            int x = (int) ((u + (corner == 1 || corner == 2 ? size : 0)) * 32768);
            int y = (int) ((v + (corner >= 2 ? size : 0)) * 32768);
            // the highest bit of each half says which way the sampling is moved
            mesh.putInt(i * MeshletBuilder.VERTEX_BYTES + 12, x | y << 16 | 0x8000_0000);
        }
    }

    @Test
    @DisplayName("a meshlet moves as far as the one of its textures that moves most, and might move while nobody knows")
    void findsMotion() {
        ByteBuffer mesh = mesh(floor(96));
        putTexture(mesh, 0, 96, 0, 0, 0.4);
        putTexture(mesh, 40, 1, 0.5, 0, 0.4);
        putTexture(mesh, 64, 32, 0.5, 0, 0.4);
        putTexture(mesh, 95, 1, 0.5, 0.5, 0.4);
        var grid = new MovingTextures.Grid(2, 2, new byte[] {MovingTextures.STILL, MovingTextures.SWAYS, MovingTextures.STILL, MovingTextures.HANGS});

        Meshlets known = MeshletBuilder.build(mesh, new int[] {384, 6}, grid);
        assertArrayEquals(new int[] {0, 1, 2}, new int[] {motion(known, 0), motion(known, 1), motion(known, 2)});
        assertNull(known.textures());

        Meshlets unknown = MeshletBuilder.build(mesh, new int[] {384, 6}, null);
        assertArrayEquals(new int[] {2, 2, 2}, new int[] {motion(unknown, 0), motion(unknown, 1), motion(unknown, 2)});
        assertArrayEquals(known.words(), MeshletBuilder.findMotion(unknown, grid).words());
        assertEquals(32, quadCount(known, 2));
    }
}
