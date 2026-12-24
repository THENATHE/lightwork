package com.thenathe.vibrancyvulkanized.render;

import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

/** The part of the screen a box can cover. */
public record ScissorRect(int x, int y, int width, int height) {
    /** Closer to the camera's plane than this, positions on the screen grow without limit. */
    private static final float CLOSEST_DEPTH = 0.01F;
    /** Pixels added on every side, so rounding never cuts a pixel off. */
    private static final float SLACK = 0.05F;

    /**
     * Takes a cube around {@code x}, {@code y}, {@code z} in the space {@code viewProjection} transforms from. Returns the
     * whole screen if the cube reaches the camera's plane or behind it, and null if it is not on screen.
     */
    public static @Nullable ScissorRect aroundCube(Matrix4fc viewProjection, float x, float y, float z, float halfSize, int screenWidth, int screenHeight) {
        Vector4f centre = new Vector4f(x, y, z, 1.0F);
        Vector4f depth = viewProjection.getRow(3, new Vector4f());
        float depthReach = halfSize * (Math.abs(depth.x) + Math.abs(depth.y) + Math.abs(depth.z));

        if (!(depth.dot(centre) - depthReach > CLOSEST_DEPTH)) {
            return new ScissorRect(0, 0, screenWidth, screenHeight);
        }

        Vector4f across = viewProjection.getRow(0, new Vector4f());
        int left = firstPixel(edge(across, depth, centre, halfSize, -1.0F), screenWidth);
        int right = lastPixel(edge(across, depth, centre, halfSize, 1.0F), screenWidth);

        Vector4f up = viewProjection.getRow(1, new Vector4f());
        int bottom = firstPixel(edge(up, depth, centre, halfSize, -1.0F), screenHeight);
        int top = lastPixel(edge(up, depth, centre, halfSize, 1.0F), screenHeight);

        return right <= left || top <= bottom ? null : new ScissorRect(left, bottom, right - left, top - bottom);
    }

    /**
     * How far the cube reaches along one axis of the screen, which goes from -1 to 1. {@code axis} and {@code depth} are rows
     * of the matrix: a point is on the screen at {@code axis · point / depth · point}. {@code direction} is 1 for the end of
     * the axis and -1 for its start.
     *
     * <p>A point lies past an edge if {@code (axis - edge * depth) · point} is positive. That is a sum with one term for each
     * side of the cube, so the signs of the three factors name the corner that lies furthest past it. The edge moves out to that
     * corner until there is none past it, usually after one or two moves. It only ever moves outwards, and there are eight
     * corners, so it ends.
     */
    private static float edge(Vector4fc axis, Vector4fc depth, Vector4fc centre, float halfSize, float direction) {
        float edge = axis.dot(centre) / depth.dot(centre);
        Vector4f corner = new Vector4f(centre);

        while (true) {
            corner.x = centre.x() + Math.copySign(halfSize, direction * (axis.x() - edge * depth.x()));
            corner.y = centre.y() + Math.copySign(halfSize, direction * (axis.y() - edge * depth.y()));
            corner.z = centre.z() + Math.copySign(halfSize, direction * (axis.z() - edge * depth.z()));
            float reached = axis.dot(corner) / depth.dot(corner);

            if (!(direction * (reached - edge) > 0.0F)) {
                return edge;
            }
            edge = reached;
        }
    }

    private static int firstPixel(float edge, int size) {
        return Math.max((int) Math.floor(toPixels(edge, size) - SLACK), 0);
    }

    private static int lastPixel(float edge, int size) {
        return Math.min((int) Math.ceil(toPixels(edge, size) + SLACK), size);
    }

    private static float toPixels(float position, int size) {
        return (position * 0.5F + 0.5F) * size;
    }
}
