package com.thenathe.litelights.render.feature.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * One box of a worn layer with thickness: the box itself, moved outwards, and walls from there down to what wears it,
 * along every edge between a drawn texel and one that isn't.
 *
 * <p>A layer is a box a little larger than the part of the body in it. The outer faces keep the layer's own texture and
 * let its holes show, as before, so only the walls are new. They run around the corners of the box: where a drawn
 * texel meets another one around a corner there is no wall, and where it doesn't, the wall stands on the slant between both
 * faces, so that nothing overlaps.
 */
public final class LayerMesh {
    /** Position, texture coordinates and normal of a corner, in blocks. */
    private static final int CORNER = 8;
    private static final int CORNERS = 4;
    /** Finer textures are taken at half their resolution, and half of that, until there are no more walls than this. */
    static final int MOST_WALLS = 512;
    /** Places closer than this are the same, in the model's pixels. */
    private static final float SAME = 1.0e-3F;
    private static final float PIXELS = 16.0F;

    /** The outer faces and then the walls. */
    private final float[] corners;
    private final int firstWall;

    private LayerMesh(float[] corners, int firstWall) {
        int quad = CORNER * CORNERS;
        if (corners.length == 0 || corners.length % quad != 0 || firstWall % quad != 0 || firstWall > corners.length) {
            throw new IllegalStateException("A layer of " + corners.length + " numbers with walls from " + firstWall + " isn't made of whole quads");
        }
        this.corners = corners;
        this.firstWall = firstWall;
    }

    /**
     * {@code thickness} is how far the layer stands out from where the game draws it, in the model's pixels. Null if the
     * layer has no depth at all then, or if its texture isn't laid on it texel by texel.
     */
    public static @Nullable LayerMesh of(ModelPart.Cube cube, TexelMask mask, float thickness) {
        Builder builder = new Builder(cube, thickness);
        if (!builder.build(mask)) {
            return null;
        }
        TexelMask used = mask;
        while (builder.walls > MOST_WALLS && used.halved() != used) {
            TexelMask coarser = used.halved();
            if (!builder.build(coarser)) {
                // the box starts in the middle of a coarser texel
                builder.build(used);
                break;
            }
            used = coarser;
        }
        if (builder.used == 0) {
            // nothing of it is drawn, which the game's own box says as well and without an empty draw
            return null;
        }
        return new LayerMesh(builder.finish(), builder.firstWall);
    }

    public int quads() {
        return corners.length / (CORNER * CORNERS);
    }

    float[] corners() {
        return corners;
    }

    /**
     * What {@link ModelPart.Cube#compile} does for the flat layer. {@code isSeenFromOrigin} leaves out the walls that look away
     * from there, about half of them, as what they belong to is in front of them.
     *
     * <p>A layer that is full of holes has thousands of walls. So which way one looks is found out before anything of it is
     * moved, by where the origin is as seen from the model, and a normal is only turned if it isn't the last one again.
     */
    public void write(PoseStack.Pose pose, VertexConsumer output, int light, int wallLight, int overlay, int color, boolean isSeenFromOrigin) {
        Matrix4f matrix = pose.pose();
        Vector3f scratch = new Vector3f();
        Vector3f normal = new Vector3f();
        Vector3f eye = isSeenFromOrigin ? matrix.invertAffine(new Matrix4f()).transformPosition(new Vector3f()) : scratch;
        float lastX = Float.NaN;
        float lastY = Float.NaN;
        float lastZ = Float.NaN;
        for (int quad = 0; quad < corners.length; quad += CORNER * CORNERS) {
            float x = corners[quad + 5];
            float y = corners[quad + 6];
            float z = corners[quad + 7];
            boolean isWall = quad >= firstWall;
            if (isWall && isSeenFromOrigin && x * (corners[quad] - eye.x) + y * (corners[quad + 1] - eye.y) + z * (corners[quad + 2] - eye.z) > 0.0F) {
                continue;
            }
            if (x != lastX || y != lastY || z != lastZ) {
                pose.transformNormal(x, y, z, normal);
                lastX = x;
                lastY = y;
                lastZ = z;
            }
            for (int at = quad; at < quad + CORNER * CORNERS; at += CORNER) {
                matrix.transformPosition(corners[at], corners[at + 1], corners[at + 2], scratch);
                output.addVertex(scratch.x, scratch.y, scratch.z, color, corners[at + 3], corners[at + 4], overlay, isWall ? wallLight : light, normal.x, normal.y, normal.z);
            }
        }
    }

    private static final class Builder {
        private final List<ModelPart.Polygon> polygons = new ArrayList<>();
        /** The box as the game draws it, and as it is around the body, in the model's pixels. */
        private final float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        private final float[] high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        private final float[] innerLow = new float[3];
        private final float[] innerHigh = new float[3];
        private final float thickness;
        private final boolean hasDepth;

        /** For the edge of every texel at the edge of a face, which ways the faces look that have a drawn texel there. */
        private final Map<List<Integer>, Integer> drawnAtEdges = new HashMap<>();
        private float[] corners = new float[CORNER * CORNERS * 32];
        private int used;
        private int firstWall;
        private int walls;

        Builder(ModelPart.Cube cube, float thickness) {
            this.thickness = thickness;
            for (ModelPart.Polygon polygon : cube.polygons) {
                if (polygon == null) {
                    continue;
                }
                polygons.add(polygon);
                for (ModelPart.Vertex vertex : polygon.vertices()) {
                    for (int axis = 0; axis < 3; axis++) {
                        low[axis] = Math.min(low[axis], along(vertex, axis));
                        high[axis] = Math.max(high[axis], along(vertex, axis));
                    }
                }
            }
            float[] size = {cube.maxX - cube.minX, cube.maxY - cube.minY, cube.maxZ - cube.minZ};
            boolean isLarger = false;
            for (int axis = 0; axis < 3; axis++) {
                float grown = Math.max(0.0F, (high[axis] - low[axis] - Math.abs(size[axis])) / 2.0F);
                innerLow[axis] = low[axis] + grown;
                innerHigh[axis] = high[axis] - grown;
                isLarger |= grown > SAME;
            }
            hasDepth = !polygons.isEmpty() && (isLarger || thickness > SAME);
        }

        private static float along(ModelPart.Vertex vertex, int axis) {
            return axis == 0 ? vertex.x() : axis == 1 ? vertex.y() : vertex.z();
        }

        boolean build(TexelMask mask) {
            used = 0;
            walls = 0;
            drawnAtEdges.clear();
            if (!hasDepth) {
                return false;
            }
            List<Face> faces = new ArrayList<>();
            for (ModelPart.Polygon polygon : polygons) {
                Face face = new Face(polygon, mask);
                if (face.texels.isUneven()) {
                    return false;
                }
                if (face.texels.hasAny()) {
                    faces.add(face);
                    face.noteEdges();
                }
            }
            faces.forEach(Face::addSurface);
            firstWall = used;
            faces.forEach(Face::addWalls);
            return true;
        }

        float[] finish() {
            return Arrays.copyOf(corners, used);
        }

        private void put(Vector3f position, float u, float v, Vector3fc normal) {
            if (used + CORNER > corners.length) {
                corners = Arrays.copyOf(corners, corners.length * 2);
            }
            corners[used++] = position.x / PIXELS;
            corners[used++] = position.y / PIXELS;
            corners[used++] = position.z / PIXELS;
            corners[used++] = u;
            corners[used++] = v;
            corners[used++] = normal.x();
            corners[used++] = normal.y();
            corners[used++] = normal.z();
        }

        /** One face of the box. */
        private final class Face {
            private final ModelPart.Polygon polygon;
            private final TexelFace texels;
            private final int facing;

            Face(ModelPart.Polygon polygon, TexelMask mask) {
                this.polygon = polygon;
                Vector3f[] places = new Vector3f[CORNERS];
                float[] us = new float[CORNERS];
                float[] vs = new float[CORNERS];
                for (int corner = 0; corner < CORNERS; corner++) {
                    ModelPart.Vertex vertex = polygon.vertices()[corner];
                    places[corner] = new Vector3f(vertex.x(), vertex.y(), vertex.z());
                    us[corner] = vertex.u();
                    vs[corner] = vertex.v();
                }
                texels = new TexelFace(places, us, vs, polygon.normal(), mask);
                int axis = Math.abs(polygon.normal().x()) > 0.5F ? 0 : Math.abs(polygon.normal().y()) > 0.5F ? 1 : 2;
                facing = axis * 2 + (polygon.normal().get(axis) > 0.0F ? 1 : 0);
            }

            /** The middle of a stretch between two crossings of the texels' grid, where the face on the other side of the edge finds it again. */
            private List<Integer> placeOf(float column, float row) {
                Vector3f place = texels.place(column, row);
                return List.of(Math.round(place.x * 512.0F), Math.round(place.y * 512.0F), Math.round(place.z * 512.0F));
            }

            void noteEdges() {
                for (int column = 0; column < texels.across(); column++) {
                    noteEdge(column, 0, column + 0.5F, 0.0F);
                    noteEdge(column, texels.down() - 1, column + 0.5F, texels.down());
                }
                for (int row = 0; row < texels.down(); row++) {
                    noteEdge(0, row, 0.0F, row + 0.5F);
                    noteEdge(texels.across() - 1, row, texels.across(), row + 0.5F);
                }
            }

            private void noteEdge(int column, int row, float middleColumn, float middleRow) {
                if (texels.isDrawn(column, row)) {
                    drawnAtEdges.merge(placeOf(middleColumn, middleRow), 1 << facing, (before, more) -> before | more);
                }
            }

            /** Whether the layer ends at the edge of the box. A face that looks the other way is the back of a thin sheet, and no corner. */
            private boolean endsAt(float middleColumn, float middleRow) {
                int sameAxis = 0b11 << (facing & ~1);
                return (drawnAtEdges.getOrDefault(placeOf(middleColumn, middleRow), 0) & ~sameAxis) == 0;
            }

            /** Where a crossing of the texels' grid is on the outside of the layer. */
            private Vector3f outer(float column, float row) {
                Vector3f first = pushedOut(texels.place(0, 0));
                Vector3f across = pushedOut(texels.place(texels.across(), 0)).sub(first);
                Vector3f down = pushedOut(texels.place(0, texels.down())).sub(first);
                return first.fma(column / texels.across(), across).fma(row / texels.down(), down);
            }

            private Vector3f pushedOut(Vector3f corner) {
                for (int axis = 0; axis < 3; axis++) {
                    float at = corner.get(axis);
                    boolean isThisFace = axis == facing >> 1;
                    boolean isHigh = isThisFace ? (facing & 1) == 1 : at > (low[axis] + high[axis]) / 2.0F;
                    corner.setComponent(axis, isHigh ? at + thickness : at - thickness);
                }
                return corner;
            }

            /** The same place on what wears the layer: straight below, but not past the edges of the body. */
            private Vector3f inner(Vector3fc outer) {
                Vector3f moved = new Vector3f(outer);
                for (int axis = 0; axis < 3; axis++) {
                    if (axis == facing >> 1) {
                        moved.setComponent(axis, (facing & 1) == 1 ? innerHigh[axis] : innerLow[axis]);
                    } else {
                        moved.setComponent(axis, Math.clamp(outer.get(axis), innerLow[axis], innerHigh[axis]));
                    }
                }
                return moved;
            }

            void addSurface() {
                int across = texels.across();
                int down = texels.down();
                float[][] places = {{0, 0}, {across, 0}, {across, down}, {0, down}};
                for (int corner = 0; corner < CORNERS; corner++) {
                    ModelPart.Vertex vertex = polygon.vertices()[corner];
                    put(outer(places[corner][0], places[corner][1]), vertex.u(), vertex.v(), polygon.normal());
                }
            }

            void addWalls() {
                texels.forEachWall(this::endsAt, wall -> {
                    Vector3f outerFrom = outer(wall.column(false), wall.row(false));
                    Vector3f outerTo = outer(wall.column(true), wall.row(true));
                    if (texels.write(wall, outerFrom, outerTo, inner(outerFrom), inner(outerTo), Builder.this::put)) {
                        walls++;
                    }
                });
            }
        }
    }
}
