package com.thenathe.layeredclouds;

import java.awt.image.BufferedImage;
import java.util.stream.IntStream;

/**
 * Pictures of boxes as a player would see them: in perspective, lit from one side by the sun, darker where cloud crowds
 * round a face and underneath. A ray for each pixel walks the grid box by box.
 */
final class CloudCamera {
    /** The boxes a picture is taken of, by cell and step; anything outside them is open air. */
    @FunctionalInterface
    interface Boxes {
        boolean solid(int cellX, int step, int cellZ);
    }

    private static final int SKY_TOP = 0x4F86D9;
    private static final int SKY_LOW = 0xAFCBF2;
    /** The sun's direction, and how bright each side is out of its light. */
    private static final double[] SUN = {-0.5, 0.72, 0.48};
    private static final double[] SHADED = {0.70, 0.70, 0.50, 0.80, 0.70, 0.70};

    private final Boxes boxes;
    private final int cell;
    private final int[] from;
    private final int[] to;

    /** @param from the first cell x, step and cell z that may hold cloud; {@code to} those past the last */
    CloudCamera(Boxes boxes, int cell, int[] from, int[] to) {
        this.boxes = boxes;
        this.cell = cell;
        this.from = from;
        this.to = to;
    }

    static CloudCamera of(LayeredBodies.Body body) {
        return new CloudCamera((x, step, z) -> StepBits.has(body.low()[x + z * body.width()], body.high()[x + z * body.width()], step),
            LayeredLevels.grid(0).cell(), new int[] {0, 0, 0}, new int[] {body.width(), StepBits.STEPS, body.depth()});
    }

    /**
     * @param eye    where the camera is, in blocks from the first box's corner
     * @param target what it looks at
     * @param view   how wide it sees, in radians
     */
    BufferedImage picture(double[] eye, double[] target, double view, int width, int height) {
        double[] ahead = unit(target[0] - eye[0], target[1] - eye[1], target[2] - eye[2]);
        double[] right = unit(-ahead[2], 0.0, ahead[0]);
        double[] up = {right[1] * ahead[2] - right[2] * ahead[1], right[2] * ahead[0] - right[0] * ahead[2],
            right[0] * ahead[1] - right[1] * ahead[0]};
        double span = Math.tan(view / 2.0);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        IntStream.range(0, height).parallel().forEach(y -> {
            for (int x = 0; x < width; x++) {
                double red = 0.0;
                double green = 0.0;
                double blue = 0.0;
                for (int sample = 0; sample < 4; sample++) {
                    double across = ((x + 0.25 + 0.5 * (sample & 1)) / width * 2.0 - 1.0) * span;
                    double down = ((y + 0.25 + 0.5 * (sample >> 1)) / height * 2.0 - 1.0) * span * height / width;
                    double[] ray = unit(ahead[0] + right[0] * across - up[0] * down, ahead[1] - up[1] * down,
                        ahead[2] + right[2] * across - up[2] * down);
                    double light = trace(eye, ray);
                    double skyShare = (y + 0.5) / height;
                    for (int part = 0; part < 3; part++) {
                        int shift = 16 - part * 8;
                        double sky = (SKY_TOP >> shift & 0xFF) * (1.0 - skyShare) + (SKY_LOW >> shift & 0xFF) * skyShare;
                        double value = light < 0.0 ? sky : Math.min(255.0, light * (part == 2 ? 252.0 : 246.0) + (part == 2 ? 8.0 : 0.0));
                        red += part == 0 ? value : 0.0;
                        green += part == 1 ? value : 0.0;
                        blue += part == 2 ? value : 0.0;
                    }
                }
                image.setRGB(x, y, (int) (red / 4.0) << 16 | (int) (green / 4.0) << 8 | (int) (blue / 4.0));
            }
        });
        return image;
    }

    /** How bright the first face a ray meets is, or −1 where it meets none. */
    private double trace(double[] eye, double[] ray) {
        double[] size = {cell, LayeredLevels.STEP, cell};
        double enter = 0.0;
        double leave = Double.MAX_VALUE;
        int side = 1;
        for (int axis = 0; axis < 3; axis++) {
            double inverse = 1.0 / (ray[axis] == 0.0 ? 1.0e-12 : ray[axis]);
            double one = (from[axis] * size[axis] - eye[axis]) * inverse;
            double other = (to[axis] * size[axis] - eye[axis]) * inverse;
            if (Math.min(one, other) > enter) {
                enter = Math.min(one, other);
                side = axis;
            }
            leave = Math.min(leave, Math.max(one, other));
        }
        if (enter >= leave) {
            return -1.0;
        }
        int[] at = new int[3];
        int[] step = new int[3];
        double[] next = new double[3];
        double[] each = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            double place = eye[axis] + ray[axis] * (enter + 1.0e-6);
            at[axis] = Math.clamp((int) Math.floor(place / size[axis]), from[axis], to[axis] - 1);
            step[axis] = ray[axis] > 0.0 ? 1 : -1;
            each[axis] = size[axis] / Math.max(1.0e-12, Math.abs(ray[axis]));
            double edge = (at[axis] + (step[axis] > 0 ? 1 : 0)) * size[axis];
            next[axis] = (edge - eye[axis]) / (ray[axis] == 0.0 ? 1.0e-12 * step[axis] : ray[axis]);
        }
        while (true) {
            if (boxes.solid(at[0], at[1], at[2])) {
                return light(at, side, -step[side]);
            }
            side = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
            at[side] += step[side];
            next[side] += each[side];
            if (at[side] < from[side] || at[side] >= to[side]) {
                return -1.0;
            }
        }
    }

    private double light(int[] at, int axis, int out) {
        int face = axis * 2 + (out > 0 ? 1 : 0);
        double sun = Math.max(0.0, SUN[axis] * out);
        // How much cloud stands before the face, near and a little further.
        int crowd = 0;
        int asked = 0;
        for (int away = 1; away <= 3; away += 2) {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    int[] near = at.clone();
                    near[axis] += out * away;
                    near[(axis + 1) % 3] += a * away;
                    near[(axis + 2) % 3] += b * away;
                    asked++;
                    crowd += solid(near) ? 1 : 0;
                }
            }
        }
        return (SHADED[face] + 0.24 * sun) * (1.0 - 0.6 * crowd / asked);
    }

    private boolean solid(int[] at) {
        for (int axis = 0; axis < 3; axis++) {
            if (at[axis] < from[axis] || at[axis] >= to[axis]) {
                return false;
            }
        }
        return boxes.solid(at[0], at[1], at[2]);
    }

    private static double[] unit(double x, double y, double z) {
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }
}
