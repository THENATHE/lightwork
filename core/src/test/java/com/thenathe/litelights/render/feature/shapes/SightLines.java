package com.thenathe.litelights.render.feature.shapes;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Looks at faces from everywhere around them, as the game draws them: each from its front only, and without the texels that are
 * see-through. Whoever meets the back of a face first looks into a shape through a hole in it.
 */
final class SightLines {
    /** Nearer to each other than this, two faces are in the same place. */
    private static final float SAME = 1.0E-4F;
    private static final float DISTANCE = 8.0F;
    /** As a share of a face or picture. */
    private static final float EDGE = 3.0E-5F;

    /** Whether a face is drawn at a place on it, by fractions of its picture. */
    interface Picture {
        boolean isDrawn(float u, float v);
    }

    /** Half of a face, as the graphics card has it. The texture goes on evenly from its first corner along two of its edges. */
    private record Triangle(Vector3f start, Vector3f first, Vector3f second, Vector3f normal, float[] us, float[] vs, Picture picture, float lip, float end) {
        /** How far along the line, or infinity. With a {@code margin} above 0 also right beside the triangle, below 0 not at its edges. */
        float distance(Vector3fc from, Vector3fc direction, float margin) {
            float slope = normal.dot(direction);
            if (Math.abs(slope) < 1.0E-6F) {
                return Float.POSITIVE_INFINITY;
            }
            float distance = new Vector3f(start).sub(from).dot(normal) / slope;
            Vector3f place = new Vector3f(from).fma(distance, direction).sub(start);
            float firstFirst = first.dot(first);
            float firstSecond = first.dot(second);
            float secondSecond = second.dot(second);
            float size = firstFirst * secondSecond - firstSecond * firstSecond;
            float alongFirst = (place.dot(first) * secondSecond - place.dot(second) * firstSecond) / size;
            float alongSecond = (place.dot(second) * firstFirst - place.dot(first) * firstSecond) / size;
            if (!(alongFirst >= -margin && alongSecond >= -margin && alongFirst + alongSecond <= 1.0F + margin)) {
                return Float.POSITIVE_INFINITY;
            }
            if (margin < 0.0F && isWithin(end, alongFirst, alongSecond)) {
                return Float.POSITIVE_INFINITY;
            }
            float u = us[0] + (us[1] - us[0]) * alongFirst + (us[2] - us[0]) * alongSecond;
            float v = vs[0] + (vs[1] - vs[0]) * alongFirst + (vs[2] - vs[0]) * alongSecond;
            return isDrawn(u, v, margin > 0.0F ? margin : Math.min(margin, -lip)) ? distance : Float.POSITIVE_INFINITY;
        }

        /** Whether a place is nearer than this to one of the edges. */
        private boolean isWithin(float length, float alongFirst, float alongSecond) {
            float area = first.cross(second, new Vector3f()).length();
            return alongSecond * area / first.length() < length || alongFirst * area / second.length() < length
                || (1.0F - alongFirst - alongSecond) * area / first.distance(second) < length;
        }

        private boolean isDrawn(float u, float v, float margin) {
            boolean isAny = false;
            boolean isAll = true;
            for (int corner = 0; corner < 4; corner++) {
                boolean isDrawn = picture.isDrawn(u + ((corner & 1) * 2 - 1) * margin, v + ((corner & 2) - 1) * margin);
                isAny |= isDrawn;
                isAll &= isDrawn;
            }
            return margin > 0.0F ? isAny : isAll;
        }
    }

    private final List<Triangle> triangles = new ArrayList<>();
    private final Vector3f least = new Vector3f(Float.MAX_VALUE);
    private final Vector3f most = new Vector3f(-Float.MAX_VALUE);

    /** The four corners in order, seen from the front. */
    void add(Vector3f[] corners, float[] us, float[] vs, Picture picture) {
        add(corners, us, vs, picture, 0.0F, 0.0F);
    }

    /**
     * With a {@code lip}, as a share of the picture, by which what is drawn may stand over the walls, and an {@code end}, by which walls may
     * cross each other. Nobody sees the back of so little.
     */
    void add(Vector3f[] corners, float[] us, float[] vs, Picture picture, float lip, float end) {
        for (int second = 2; second < 4; second++) {
            Vector3f along = new Vector3f(corners[second - 1]).sub(corners[0]);
            Vector3f across = new Vector3f(corners[second]).sub(corners[0]);
            Vector3f normal = along.cross(across, new Vector3f());
            if (normal.length() > 1.0E-9F) {
                triangles.add(new Triangle(corners[0], along, across, normal.normalize(), new float[] {us[0], us[second - 1], us[second]},
                    new float[] {vs[0], vs[second - 1], vs[second]}, picture, lip, end));
            }
        }
        for (Vector3f corner : corners) {
            least.min(corner);
            most.max(corner);
        }
    }

    /** A box that nothing is seen through, such as the block that a shape is on. */
    void addBox(Vector3fc low, Vector3fc high) {
        Vector3f from = new Vector3f(least);
        Vector3f to = new Vector3f(most);
        for (int axis = 0; axis < 3; axis++) {
            int next = (axis + 1) % 3;
            int last = (axis + 2) % 3;
            for (boolean isHigh : new boolean[] {false, true}) {
                float[][] places = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
                Vector3f[] corners = new Vector3f[4];
                for (int corner = 0; corner < 4; corner++) {
                    float[] place = places[isHigh ? corner : 3 - corner];
                    corners[corner] = new Vector3f().setComponent(axis, (isHigh ? high : low).get(axis))
                        .setComponent(next, (place[0] > 0 ? high : low).get(next)).setComponent(last, (place[1] > 0 ? high : low).get(last));
                }
                add(corners, new float[4], new float[4], (u, v) -> true);
            }
        }
        // it is looked at what is on the box, not at the box
        least.set(from);
        most.set(to);
    }

    /** How many of so many looks from all around end inside of something, with the first of them in {@code example}. */
    int holes(int looks, StringBuilder example) {
        Random random = new Random(12);
        int holes = 0;
        for (int look = 0; look < looks; look++) {
            Vector3f direction = new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).normalize();
            Vector3f target = new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat()).mul(new Vector3f(most).sub(least)).add(least);
            Vector3f from = new Vector3f(target).fma(-DISTANCE, direction);
            float front = Float.POSITIVE_INFINITY;
            float back = Float.POSITIVE_INFINITY;
            for (Triangle triangle : triangles) {
                // right on an edge, rounding must not make a hole
                if (triangle.normal.dot(direction) < 0.0F) {
                    front = Math.min(front, triangle.distance(from, direction, EDGE));
                } else {
                    back = Math.min(back, triangle.distance(from, direction, -EDGE));
                }
            }
            if (back < front - SAME) {
                if (holes == 0) {
                    example.append("at ").append(new Vector3f(from).fma(back, direction)).append(" looking along ").append(direction);
                }
                holes++;
            }
        }
        return holes;
    }
}
