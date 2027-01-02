package com.thenathe.lightwork.lighting.surface;

import com.thenathe.lightwork.lighting.SurfaceKind;
import java.util.Arrays;

/**
 * Works out how high each texel of a block's texture stands, from 1 for the face of the block to 0 for the deepest there is.
 *
 * <p>A texture only has colours, so this looks for what they are a picture of rather than taking every dark texel for a
 * hole:
 *
 * <ul>
 * <li>Texels that have nothing to do with their neighbours are grain, as in dirt and sand. Those textures are flat.
 * <li>Lines that go all the way across are the joints of bricks, tiles and boards. What lies between them is flat, and the
 * joints are as straight and complete as they are meant to be, whatever single texels in them look like.
 * <li>Anything else that is drawn, such as cobbles, gets rounded shapes in a few steps.
 * </ul>
 *
 * <p>How deep all of that is doesn't follow from how dark it is drawn, or the pale boards of oak with their nearly black gaps
 * would be deeper than cobblestone. A line only has to be clearly darker than what is around it. From there on it is as deep
 * as such a line is in what the block is made of, see {@link SurfaceKind}.
 */
final class SurfaceHeights {
    /** What to look for in a texture. */
    enum Shape {
        /** Joints, or else rounded shapes. */
        AUTO,
        DARK_JOINTS,
        LIGHT_JOINTS,
        /** Only rounded shapes. */
        NO_JOINTS,
        /** What has another colour than the rest sticks out, like the gems in ore. */
        SPOTS,
        FLAT
    }

    /** How alike neighbours have to be for a texture to be more than grain, and to be drawn without a doubt. */
    private static final float GRAIN = 0.14F;
    private static final float DRAWN = 0.3F;

    /** How much of a line has to be deep. One between two others is short, so a single texel counts for more there. */
    private static final float COMPLETE = 0.86F;
    private static final float COMPLETE_SHORT = 0.65F;
    /** How much darker than what is around it a joint is, and less than that in textures with little contrast. */
    private static final float JOINT = 0.09F;
    private static final float FAINT_JOINT = 0.02F;
    /** From this on a joint is as deep as it gets. Others are less so, down to a part of that. */
    private static final float DEEP_JOINT = 0.3F;
    private static final float SHALLOW = 0.4F;

    private static final float SECOND_COLOR = 0.1F;
    /** How far from the usual colour of a texture, in parts of that, a spot is. */
    private static final float SPOT = 0.2F;
    private static final int STEPS = 4;
    /** How much lower than what is next to it a texel of a shape can be. More would be a cliff, where only a colour changes. */
    private static final float STEEPEST = 0.5F;
    /** How far apart the light and the dark parts of a texture are for its shapes to count, in parts of the light ones. */
    private static final float PAINTED = 0.04F;
    private static final float SHAPED = 0.16F;
    /** How high the gems of ore stand above the rock, and how much of the rock's own shape there is between them. */
    private static final float GEM = 0.35F;
    private static final float AROUND_GEMS = 0.5F;

    private final int width;
    private final int height;
    /** Texels that count as one, so that packs with a higher resolution get the same shapes. */
    private final int step;
    /** Whether what is bright is deep. */
    private final boolean isInverted;
    private final SurfaceKind kind;

    SurfaceHeights(int width, int height, boolean isInverted, SurfaceKind kind) {
        this.width = width;
        this.height = height;
        step = Math.max(width / 16, 1);
        this.isInverted = isInverted;
        this.kind = kind;
    }

    /** {@code colors} has red, green and blue from 0 to 1 for each texel, NaN for holes. */
    static float[] of(int width, int height, float[] colors, SurfaceMaterial material) {
        Shape shape = material.shape();
        // below 0 dark is high
        boolean isInverted = material.relief() < 0.0F || shape == Shape.LIGHT_JOINTS;
        float[] heights = new SurfaceHeights(width, height, isInverted, material.kind()).find(colors, shape);

        for (int i = 0; i < heights.length; i++) {
            heights[i] = Math.max(1.0F - (1.0F - heights[i]) * material.strength(), 0.0F);
        }

        return heights;
    }

    /**
     * How much of what is drawn on each texel still says something about it once its height is known. The dark of a groove was
     * what made it one, and would make its edges steeper again if it counted a second time.
     */
    static float[] leftToSee(float[] heights, SurfaceKind kind) {
        if (kind == SurfaceKind.GIVEN) {
            return heights;
        }

        float lowest = 1.0F;

        for (float height : heights) {
            lowest = Math.min(lowest, height);
        }

        var left = new float[heights.length];

        for (int i = 0; i < left.length; i++) {
            left[i] = lowest > 0.99F ? 1.0F : (heights[i] - lowest) / (1.0F - lowest);
        }

        return left;
    }

    private float[] find(float[] colors, Shape shape) {
        if (shape == Shape.FLAT) {
            return flat();
        }

        var brightness = new float[width * height];

        for (int i = 0; i < brightness.length; i++) {
            brightness[i] = colors[i * 3] * 0.3F + colors[i * 3 + 1] * 0.59F + colors[i * 3 + 2] * 0.11F;

            // what has holes is a plant, a grate or a window
            if (Float.isNaN(brightness[i])) {
                return flat();
            }
        }

        if (shape == Shape.SPOTS) {
            return spots(colors, brightness);
        }

        if (shape != Shape.NO_JOINTS) {
            float[] heights = findJoints(colors, brightness, shape);

            if (heights != null) {
                return heights;
            }
        }

        return shapes(brightness);
    }

    private float[] flat() {
        var heights = new float[width * height];
        Arrays.fill(heights, 1.0F);
        return heights;
    }

    // joints

    /** Null if there are none that go all the way across. */
    private float[] findJoints(float[] colors, float[] brightness, Shape shape) {
        if (shape == Shape.AUTO) {
            // the mortar of bricks is brighter than their shaded sides, its colour is what sets it apart
            float[] second = secondColor(colors);
            boolean[] found = second == null ? null : lines(second);

            if (found != null && isNarrow(found) && covers(found, second)) {
                return joints(found, kind.jointDepth);
            }
        }

        float[] around = medians(brightness);
        var depth = new float[brightness.length];

        for (int i = 0; i < depth.length; i++) {
            float darker = (around[i] - brightness[i]) / Math.max(around[i], 0.08F);
            depth[i] = isInverted ? -darker : darker;
        }

        boolean[] found = lines(depth);
        return found == null ? null : joints(found, jointDepth(found, depth) * kind.jointDepth);
    }

    /** A line that is hardly darker than the rest, like the one along sandstone, is only a shallow one. */
    private static float jointDepth(boolean[] joint, float[] depth) {
        float sum = 0.0F;
        int count = 0;

        for (int i = 0; i < joint.length; i++) {
            if (joint[i]) {
                sum += depth[i];
                count++;
            }
        }

        return SHALLOW + (1.0F - SHALLOW) * SurfaceTexels.smoothstep(JOINT, DEEP_JOINT, sum / count);
    }

    private float[] joints(boolean[] joint, float depth) {
        float[] heights = flat();

        for (int i = 0; i < heights.length; i++) {
            heights[i] = joint[i] ? 1.0F - depth : 1.0F;
        }

        return heights;
    }

    /** Rows and columns where {@code depth} is high all along. Columns only have to reach from one row to the next. */
    private boolean[] lines(float[] depth) {
        var joint = new boolean[depth.length];
        float least = Math.clamp(spread(depth) * 1.2F, FAINT_JOINT, JOINT);
        boolean[] rows = narrowed(strengths(height, y -> strength(depth, 0, y, 1, 0, width, least, COMPLETE)));
        int first = -1;

        for (int y = 0; y < height; y++) {
            if (rows[y]) {
                first = first < 0 ? y : first;
                Arrays.fill(joint, y * width, (y + 1) * width, true);
            }
        }

        if (first < 0) {
            boolean[] columns = narrowed(strengths(width, x -> strength(depth, x, 0, 0, 1, height, least, COMPLETE)));

            for (int i = 0; i < joint.length; i++) {
                joint[i] = columns[i % width];
            }

            return contains(columns) ? joint : null;
        }

        for (int start = first; start < first + height; start++) {
            int length = 0;

            while (length < height && !rows[(start + 1 + length) % height]) {
                length++;
            }

            // a texel or two of a colour isn't a joint yet
            if (rows[start % height] && length >= 2 * step) {
                int top = start + 1;
                int rowCount = length;
                boolean[] ends = narrowed(strengths(width, x -> strength(depth, x, top, 0, 1, rowCount, least, COMPLETE_SHORT)));

                for (int i = 0; i < rowCount * width; i++) {
                    if (ends[i % width]) {
                        joint[(top + i / width) % height * width + i % width] = true;
                    }
                }
            }
        }

        return joint;
    }

    /** Whether no row or column of joints is wider than two texels. The grass on the side of a block isn't a joint. */
    private boolean isNarrow(boolean[] joint) {
        int widest = 2 * step + 1;

        for (int i = 0; i < joint.length; i++) {
            boolean isWide = joint[i];

            for (int across = 0; across < widest && isWide; across++) {
                for (int down = 0; down < widest && isWide; down++) {
                    isWide = joint[(i / width + down) % height * width + (i + across) % width];
                }
            }

            if (isWide) {
                return false;
            }
        }

        return true;
    }

    /** Whether the joints are most of what has the second colour. */
    private static boolean covers(boolean[] joint, float[] second) {
        int inJoints = 0;
        int all = 0;

        for (int i = 0; i < joint.length; i++) {
            if (second[i] > 0.0F) {
                all++;
                inJoints += joint[i] ? 1 : 0;
            }
        }

        return inJoints * 4 >= all * 3;
    }

    private interface Line {
        float strength(int index);
    }

    private static float[] strengths(int count, Line line) {
        var strengths = new float[count];

        for (int i = 0; i < count; i++) {
            strengths[i] = line.strength(i);
        }

        return strengths;
    }

    /** The average of {@code depth} along a line, 0 if it isn't a joint. */
    private float strength(float[] depth, int x, int y, int stepX, int stepY, int length, float least, float complete) {
        float sum = 0.0F;
        int deep = 0;

        for (int i = 0; i < length; i++) {
            float value = at(depth, x + i * stepX, y + i * stepY);
            sum += Math.min(value, 0.3F);
            deep += value >= least / 2 ? 1 : 0;
        }

        return deep >= length * complete && sum >= length * least ? sum / length : 0.0F;
    }

    /** Next to a joint is often the shaded edge of a brick. Of lines side by side only the deepest is a joint. */
    private boolean[] narrowed(float[] strengths) {
        int count = strengths.length;
        var result = new boolean[count];

        for (int i = 0; i < count; i++) {
            boolean isDeepest = strengths[i] > 0.0F;

            for (int offset = -step; offset <= step && isDeepest; offset++) {
                float other = strengths[Math.floorMod(i + offset, count)];
                isDeepest = strengths[i] >= other * 0.95F;
            }

            result[i] = isDeepest;
        }

        return result;
    }

    private static float spread(float[] values) {
        double sum = 0.0;
        double squares = 0.0;

        for (float value : values) {
            sum += value;
            squares += value * value;
        }

        double average = sum / values.length;
        return (float) Math.sqrt(Math.max(squares / values.length - average * average, 0.0));
    }

    private static boolean contains(boolean[] values) {
        for (boolean value : values) {
            if (value) {
                return true;
            }
        }

        return false;
    }

    /** 1 where the texture has the rarer of two clearly different colours, whatever their brightness. Null if it hasn't two. */
    private float[] secondColor(float[] colors) {
        int size = width * height;
        var hues = new float[size * 3];
        int first = 0;
        int second = 0;

        for (int i = 0; i < size; i++) {
            float sum = Math.max(colors[i * 3] + colors[i * 3 + 1] + colors[i * 3 + 2], 0.05F);

            for (int channel = 0; channel < 3; channel++) {
                hues[i * 3 + channel] = colors[i * 3 + channel] / sum;
            }

            first = hues[i * 3] < hues[first * 3] ? i : first;
            second = hues[i * 3] > hues[second * 3] ? i : second;
        }

        float[] one = Arrays.copyOfRange(hues, first * 3, first * 3 + 3);
        float[] other = Arrays.copyOfRange(hues, second * 3, second * 3 + 3);
        var isOther = new boolean[size];
        int others = 0;

        for (int round = 0; round < 6; round++) {
            var sums = new float[6];
            others = 0;

            for (int i = 0; i < size; i++) {
                isOther[i] = distance(hues, i, other) < distance(hues, i, one);
                others += isOther[i] ? 1 : 0;

                for (int channel = 0; channel < 3; channel++) {
                    sums[(isOther[i] ? 3 : 0) + channel] += hues[i * 3 + channel];
                }
            }

            if (others == 0 || others == size) {
                return null;
            }

            for (int channel = 0; channel < 3; channel++) {
                one[channel] = sums[channel] / (size - others);
                other[channel] = sums[3 + channel] / others;
            }
        }

        int fewer = Math.min(others, size - others);

        if (distance(other, 0, one) < SECOND_COLOR || fewer < size / 10 || fewer > size * 45 / 100) {
            return null;
        }

        var result = new float[size];

        for (int i = 0; i < size; i++) {
            result[i] = isOther[i] == (others == fewer) ? 1.0F : 0.0F;
        }

        return result;
    }

    private static float distance(float[] hues, int index, float[] other) {
        float red = hues[index * 3] - other[0];
        float green = hues[index * 3 + 1] - other[1];
        float blue = hues[index * 3 + 2] - other[2];
        return (float) Math.sqrt(red * red + green * green + blue * blue);
    }

    // shapes

    private float[] spots(float[] colors, float[] brightness) {
        var common = new float[3];
        var channel = new float[width * height];

        for (int c = 0; c < 3; c++) {
            for (int i = 0; i < channel.length; i++) {
                channel[i] = colors[i * 3 + c];
            }

            Arrays.sort(channel);
            common[c] = channel[channel.length / 2];
        }

        for (int i = 0; i < channel.length; i++) {
            channel[i] = distance(colors, i, common);
        }

        // the grain of the stone around them doesn't count
        float[] sorted = channel.clone();
        Arrays.sort(sorted);
        float limit = Math.max(SPOT * (common[0] + common[1] + common[2]), sorted[sorted.length / 2] * 2.5F);
        var heights = new float[channel.length];
        float ground = 1.0F - (kind == SurfaceKind.GIVEN ? 1.0F / STEPS : GEM);

        for (int i = 0; i < heights.length; i++) {
            heights[i] = channel[i] > limit ? 1.0F : ground;
        }

        heights = withoutSpecks(heights);

        if (kind == SurfaceKind.GIVEN) {
            return heights;
        }

        // the rock as it would be without them
        float rock = common[0] * 0.3F + common[1] * 0.59F + common[2] * 0.11F;
        var around = brightness.clone();

        for (int i = 0; i < around.length; i++) {
            around[i] = heights[i] == 1.0F ? rock : around[i];
        }

        float[] shapes = shapes(around);

        for (int i = 0; i < heights.length; i++) {
            heights[i] -= heights[i] == 1.0F ? 0.0F : (1.0F - shapes[i]) * AROUND_GEMS;
        }

        return heights;
    }

    private float[] shapes(float[] brightness) {
        if (isInverted) {
            float brightest = 0.0F;

            for (float value : brightness) {
                brightest = Math.max(brightest, value);
            }

            brightness = brightness.clone();

            for (int i = 0; i < brightness.length; i++) {
                brightness[i] = brightest - brightness[i];
            }
        }

        float across = likeness(brightness, step, 0);
        float down = likeness(brightness, 0, step);
        float weight = SurfaceTexels.smoothstep(GRAIN, DRAWN, Math.max((across + down) / 2, Math.max(across, down) - 0.25F));

        if (weight <= 0.0F && kind.leastShape == 0.0F) {
            return flat();
        }

        // bark and other grain that runs one way is smoothed along it twice, across it its lines would be gone
        float[] smooth = brightness;

        if (Math.abs(across - down) < 0.25F) {
            smooth = blur(blur(smooth, step, 0), 0, step);
        } else if (across < down) {
            smooth = blur(blur(smooth, 0, step), 0, step);
        } else {
            smooth = blur(blur(smooth, step, 0), step, 0);
        }

        float[] sorted = smooth.clone();
        Arrays.sort(sorted);
        float low = sorted[sorted.length / 10];
        float high = sorted[sorted.length * 6 / 10];
        float contrast = (high - low) / Math.max(high, 0.08F);
        // what hardly changes is painted, not shaped, unless it is of something that is never even
        weight = Math.max(weight * SurfaceTexels.smoothstep(PAINTED, SHAPED, contrast),
                kind.leastShape * SurfaceTexels.smoothstep(PAINTED / 2, PAINTED, contrast)) * kind.shapeDepth;
        var heights = new float[smooth.length];

        for (int i = 0; i < heights.length; i++) {
            float shape = Math.clamp((smooth[i] - low) / Math.max(high - low, 0.01F), 0.0F, 1.0F);
            heights[i] = 1.0F - Math.round(weight * (1.0F - shape) * STEPS) / (float) STEPS;
        }

        // twice, as filling in a texel can leave the next one on its own
        heights = withoutSpecks(withoutSpecks(heights));
        return kind == SurfaceKind.GIVEN ? heights : withoutCliffs(heights);
    }

    /** Raises what is too far below any of the four texels next to it, and then what is too far below those. */
    private float[] withoutCliffs(float[] heights) {
        float[] result = heights;

        // no shape is deeper than twice what is allowed for one step
        for (int round = 0; round < 2; round++) {
            var raised = new float[result.length];

            for (int i = 0; i < raised.length; i++) {
                int x = i % width;
                int y = i / width;
                float across = Math.max(at(result, x - step, y), at(result, x + step, y));
                float down = Math.max(at(result, x, y - step), at(result, x, y + step));
                raised[i] = Math.max(result[i], Math.max(across, down) - STEEPEST);
            }

            result = raised;
        }

        return result;
    }

    /** How alike neighbours are, from about 0 where every texel is on its own to 1. */
    float likeness(float[] values, int stepX, int stepY) {
        double sum = 0.0;

        for (float value : values) {
            sum += value;
        }

        float average = (float) (sum / values.length);
        double alike = 0.0;
        double all = 1e-9;

        for (int i = 0; i < values.length; i++) {
            float own = values[i] - average;
            alike += own * (at(values, i % width + stepX, i / width + stepY) - average);
            all += own * own;
        }

        return (float) (alike / all);
    }

    /** Texels that hardly any of the eight around them are level with take the middle height of those. */
    private float[] withoutSpecks(float[] heights) {
        var result = new float[heights.length];
        var window = new float[8];

        for (int i = 0; i < heights.length; i++) {
            int level = 0;

            for (int n = 0; n < 8; n++) {
                int place = n < 4 ? n : n + 1;
                window[n] = at(heights, i % width + (place % 3 - 1) * step, i / width + (place / 3 - 1) * step);
                level += Math.abs(window[n] - heights[i]) < 0.01F ? 1 : 0;
            }

            Arrays.sort(window);
            result[i] = level < 2 ? window[4] : heights[i];
        }

        return result;
    }

    /** Of seven by seven texels around each. In packs with a higher resolution all of those that count as one share it. */
    private float[] medians(float[] values) {
        if (step > 1) {
            int columns = (width + step - 1) / step;
            int rows = (height + step - 1) / step;
            var coarse = new SurfaceHeights(columns, rows, isInverted, kind);
            float[] around = coarse.medians(averages(values, columns, rows));
            var result = new float[values.length];

            for (int i = 0; i < result.length; i++) {
                result[i] = around[i / width / step * columns + i % width / step];
            }

            return result;
        }

        var result = new float[values.length];
        var window = new float[49];

        for (int i = 0; i < values.length; i++) {
            for (int n = 0; n < window.length; n++) {
                window[n] = at(values, i % width + (n % 7 - 3) * step, i / width + (n / 7 - 3) * step);
            }

            Arrays.sort(window);
            result[i] = window[window.length / 2];
        }

        return result;
    }

    private float[] averages(float[] values, int columns, int rows) {
        var averages = new float[columns * rows];
        var counts = new int[averages.length];

        for (int i = 0; i < values.length; i++) {
            int index = i / width / step * columns + i % width / step;
            averages[index] += values[i];
            counts[index]++;
        }

        for (int i = 0; i < averages.length; i++) {
            averages[i] /= counts[i];
        }

        return averages;
    }

    float[] blur(float[] values, int stepX, int stepY) {
        var result = new float[values.length];

        for (int i = 0; i < values.length; i++) {
            int x = i % width;
            int y = i / width;
            result[i] = values[i] / 2 + (at(values, x - stepX, y - stepY) + at(values, x + stepX, y + stepY)) / 4;
        }

        return result;
    }

    /** Most blocks continue on the other side. */
    private float at(float[] values, int x, int y) {
        return SurfaceTexels.at(values, width, height, x, y);
    }
}
