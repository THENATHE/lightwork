package com.thenathe.litelights.render.feature.shapes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class LayerMeshTest {
    private static final int CORNER = 8;

    /** A box of 4 pixels each way from the origin, its texture 16 pixels each way. */
    private static ModelPart.Cube box(float grow, boolean mirror) {
        return new ModelPart.Cube(0, 0, 0, 0, 0, 4, 4, 4, grow, grow, grow, mirror, 16, 16, EnumSet.allOf(Direction.class));
    }

    private static TexelMask full() {
        String[] rows = new String[16];
        Arrays.fill(rows, "################");
        return TexelMaskTest.of(rows);
    }

    /** {@code north} and {@code east} are what is drawn on these two faces, four rows of four. */
    private static TexelMask faces(String[] north, String[] east) {
        String[] rows = new String[16];
        Arrays.fill(rows, "................");
        for (int row = 0; row < 4; row++) {
            rows[4 + row] = "...." + north[row] + east[row] + "....";
        }
        return TexelMaskTest.of(rows);
    }

    private static Vector3f position(LayerMesh mesh, int quad, int corner) {
        int at = (quad * 4 + corner) * CORNER;
        return new Vector3f(mesh.corners()[at], mesh.corners()[at + 1], mesh.corners()[at + 2]).mul(16.0F);
    }

    private static Vector3f normal(LayerMesh mesh, int quad) {
        int at = quad * 4 * CORNER + 5;
        return new Vector3f(mesh.corners()[at], mesh.corners()[at + 1], mesh.corners()[at + 2]);
    }

    private static Vector3f geometricNormal(LayerMesh mesh, int quad) {
        Vector3f start = position(mesh, quad, 0);
        return position(mesh, quad, 1).sub(start).cross(position(mesh, quad, 3).sub(start)).normalize();
    }

    private static void checkFacing(LayerMesh mesh) {
        for (int quad = 0; quad < mesh.quads(); quad++) {
            assertEquals(1.0F, geometricNormal(mesh, quad).dot(normal(mesh, quad)), 1.0e-3F, "quad " + quad);
        }
    }

    /** Every edge belongs to two quads, so nothing can be looked through. Only for shapes without a body in them. */
    private static Map<Set<Vector3f>, Integer> edges(LayerMesh mesh) {
        Map<Set<Vector3f>, Integer> count = new HashMap<>();
        for (int quad = 0; quad < mesh.quads(); quad++) {
            for (int corner = 0; corner < 4; corner++) {
                count.merge(Set.of(rounded(position(mesh, quad, corner)), rounded(position(mesh, quad, (corner + 1) % 4))), 1, Integer::sum);
            }
        }
        return count;
    }

    private static Vector3f rounded(Vector3f position) {
        return new Vector3f(Math.round(position.x * 100) / 100.0F, Math.round(position.y * 100) / 100.0F, Math.round(position.z * 100) / 100.0F);
    }

    @Test
    void aFullBoxOnlyGrows() {
        LayerMesh mesh = LayerMesh.of(box(0.25F, false), full(), 0.5F);
        assertNotNull(mesh);
        assertEquals(6, mesh.quads());
        checkFacing(mesh);
        for (int quad = 0; quad < 6; quad++) {
            for (int corner = 0; corner < 4; corner++) {
                Vector3f place = position(mesh, quad, corner);
                assertTrue(Math.abs(Math.abs(place.x - 2) - 2.75F) < 1.0e-4F && Math.abs(Math.abs(place.z - 2) - 2.75F) < 1.0e-4F, place.toString());
            }
        }
    }

    @Test
    void aTexelAloneIsABoxWithoutABottom() {
        LayerMesh mesh = LayerMesh.of(box(0.0F, false), faces(new String[] {"....", ".#..", "....", "...."}, new String[] {"....", "....", "....", "...."}), 1.0F);
        assertEquals(1 + 4, mesh.quads());
        checkFacing(mesh);
        for (int quad = 1; quad < mesh.quads(); quad++) {
            float lowest = Float.MAX_VALUE;
            float highest = -Float.MAX_VALUE;
            for (int corner = 0; corner < 4; corner++) {
                lowest = Math.min(lowest, position(mesh, quad, corner).z);
                highest = Math.max(highest, position(mesh, quad, corner).z);
            }
            assertEquals(-1.0F, lowest, 1.0e-4F, "out to the front, which is towards the north");
            assertEquals(0.0F, highest, 1.0e-4F, "down to the body");
        }
    }

    @Test
    void theWallsOfOneSideAreOnePiece() {
        LayerMesh mesh = LayerMesh.of(box(0.0F, false), faces(new String[] {"....", ".##.", ".##.", "...."}, new String[] {"....", "....", "....", "...."}), 1.0F);
        assertEquals(1 + 4, mesh.quads());
    }

    @Test
    void theLayerGoesOnAroundACorner() {
        String[] none = {"....", "....", "....", "...."};
        String[] band = {"....", "####", "....", "...."};
        LayerMesh alone = LayerMesh.of(box(0.5F, false), faces(band, none), 0.5F);
        assertEquals(1 + 4, alone.quads());
        LayerMesh around = LayerMesh.of(box(0.5F, false), faces(band, band), 0.5F);
        // above and below on both faces, and one end each
        assertEquals(2 + 4 + 2, around.quads());
        checkFacing(around);
    }

    @Test
    void aMirroredBoxHasItsWallsOutsideToo() {
        LayerMesh mesh = LayerMesh.of(box(0.25F, true), faces(new String[] {"#...", ".#..", "..##", "...."}, new String[] {"##..", "#..#", "....", ".#.."}), 0.5F);
        checkFacing(mesh);
    }

    @Test
    void whatTouchesOnTheOutsideTouchesEverywhere() {
        LayerMesh mesh = LayerMesh.of(box(0.0F, false), faces(new String[] {"....", ".##.", ".#..", "...."}, new String[] {"....", "....", "....", "...."}), 1.0F);
        assertTrue(edges(mesh).values().stream().allMatch(count -> count <= 2));
        checkFacing(mesh);
    }

    @Test
    void aLayerWithoutDepthStaysFlat() {
        assertNull(LayerMesh.of(box(0.0F, false), full(), 0.0F));
        assertNotNull(LayerMesh.of(box(0.25F, false), full(), 0.0F));
    }

    @Test
    void aTextureThatIsNotLaidOnByTexelsStaysFlat() {
        // three texels for four pixels
        String[] rows = new String[12];
        Arrays.fill(rows, "############");
        rows[5] = "####..######";
        assertNull(LayerMesh.of(new ModelPart.Cube(1, 0, 0, 0, 0, 4, 4, 4, 0, 0, 0, false, 16, 16, EnumSet.allOf(Direction.class)),
                TexelMaskTest.of(rows), 0.5F));
    }

    @Test
    void aFineTextureIsTakenMoreCoarselyWhereThereWouldBeTooManyWalls() {
        int size = 256;
        String[] rows = new String[size];
        for (int row = 0; row < size; row++) {
            StringBuilder line = new StringBuilder();
            for (int column = 0; column < size; column++) {
                boolean isDrawn = column % 2 == 0 && row % 2 == 0 || column / 16 % 2 == 0;
                line.append(isDrawn ? '#' : '.');
            }
            rows[row] = line.toString();
        }
        LayerMesh mesh = LayerMesh.of(box(0.25F, false), TexelMaskTest.of(rows), 0.5F);
        assertNotNull(mesh);
        assertTrue(mesh.quads() <= LayerMesh.MOST_WALLS + 6, mesh.quads() + " quads");
    }

    @Test
    void aSheetHasEdgesAllAround() {
        // the reins of a saddle: a box without any width, whose two sides are the same picture
        ModelPart.Cube sheet = new ModelPart.Cube(0, 0, 0, 0, 0, 0, 4, 4, 0, 0, 0, false, 16, 16, EnumSet.allOf(Direction.class));
        String[] rows = new String[16];
        Arrays.fill(rows, "................");
        Arrays.fill(rows, 4, 8, "########........");
        LayerMesh mesh = LayerMesh.of(sheet, TexelMaskTest.of(rows), 0.25F);
        assertEquals(2 + 8, mesh.quads());
        checkFacing(mesh);
    }

    @Test
    void wallsThatLookAwayAreLeftOutInTheLevelOnly() {
        LayerMesh mesh = LayerMesh.of(box(0.5F, false), faces(new String[] {"....", ".##.", ".##.", "...."}, new String[] {"....", "....", "....", "...."}), 0.5F);
        assertNotNull(mesh);
        PoseStack poses = new PoseStack();
        poses.translate(-2.0F, -1.0F, 3.0F);

        assertEquals(mesh.quads() * 4, verticesWritten(mesh, poses.last(), false));
        int seen = verticesWritten(mesh, poses.last(), true);
        assertEquals(0, seen % 4);
        // of the four walls around the picture, the two on the camera's side
        assertEquals(mesh.quads() * 4 - 2 * 4, seen);
    }

    private static int verticesWritten(LayerMesh mesh, PoseStack.Pose pose, boolean isSeenFromOrigin) {
        int[] vertices = new int[1];
        VertexConsumer counter = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
            (proxy, method, arguments) -> {
                if (method.getName().equals("addVertex")) {
                    vertices[0]++;
                }
                return proxy;
            });
        mesh.write(pose, counter, 0, 0, 0, -1, isSeenFromOrigin);
        return vertices[0];
    }
}
