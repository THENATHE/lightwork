package com.thenathe.lightwork.render.gridrays;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The boxes of mobs and of everything else that moves, as grid rays read them: in groups of eight that are near each
 * other, each group with a box around all of its own. A ray compares itself with the few groups first and only looks
 * into those it crosses.
 *
 * <p>The nearest mobs can each be a few boxes that follow their shape ({@link MoverShapes}). Such a mob is a group
 * of its own with a mark, and a ray that starts inside the box around the group is on the mob itself: none of its
 * boxes shade it.
 *
 * <p>Most rays are nowhere near a mob, and two pictures of bits in front of the groups tell them so in one read: where
 * the boxes are as the sun or moon sees them, for a ray towards it, and which parts of the world have a box within a
 * lamp's reach, for a ray towards a lamp there.
 *
 * <p>A ray that one of the pictures does not spare would compare itself with every group there is, and with many mobs
 * around that is most of what it costs. So each picture has a coarser one beside it that names the groups, a bit for
 * each: a ray only looks at the groups that are near its own way.
 */
public final class MoverBoxes {
    public static final int GROUP_SIZE = 8;
    /** How many mobs are in several boxes at most, the nearest ones: the others are the one box the game gives them. */
    public static final int MOST_IN_PARTS = 16;
    /** How many boxes there are at most beside those. */
    public static final int MOST_BOXES = GROUP_SIZE * 32;
    public static final int MOST_GROUPS = MOST_BOXES / GROUP_SIZE + MOST_IN_PARTS;
    /**
     * A group's own box in eight words, then six for each of its boxes. Same as in grid_rays.glsl. The seventh word
     * of the eight is 1 for a group that is one mob.
     */
    public static final int GROUP_WORDS = 8 + GROUP_SIZE * 6;
    /**
     * How far inside its edges a box casts, in blocks. A ray that starts in a box doesn't see it, so that a mob isn't
     * in the shadow of itself, and the ground a mob stands on starts its rays barely above the box's underside.
     */
    public static final float INSET = 0.02f;

    /** The picture of where the boxes are as the light sees them: this many bits a side, a word for 32 of them. */
    public static final int FOOTPRINT_SIZE = 128;
    public static final int FOOTPRINT_WORDS = FOOTPRINT_SIZE * FOOTPRINT_SIZE / 32;
    /** Which cells of {@link #LAMP_CELL} blocks around the camera's block have a box within a lamp's reach: this many a side. */
    public static final int LAMP_CELLS = 32;
    public static final int LAMP_CELL = 16;
    public static final int LAMP_CELL_WORDS = LAMP_CELLS * LAMP_CELLS * LAMP_CELLS / 32;
    /** Which groups are in each square of {@link #SUN_GROUPS_CELL} places a side of the first picture: two words of bits. */
    public static final int SUN_GROUPS_CELL = 4;
    public static final int SUN_GROUPS_SIZE = FOOTPRINT_SIZE / SUN_GROUPS_CELL;
    public static final int SUN_GROUPS_AT = FOOTPRINT_WORDS + LAMP_CELL_WORDS;
    public static final int SUN_GROUPS_WORDS = SUN_GROUPS_SIZE * SUN_GROUPS_SIZE * 2;
    /**
     * Which groups have a box within a lamp's reach of each cell of {@link #LAMP_GROUPS_CELL} blocks, this many a side
     * around the camera's block: two words of bits. A lamp further out compares its rays with every group.
     */
    public static final int LAMP_GROUPS_CELLS = 16;
    public static final int LAMP_GROUPS_CELL = 8;
    public static final int LAMP_GROUPS_AT = SUN_GROUPS_AT + SUN_GROUPS_WORDS;
    public static final int LAMP_GROUPS_WORDS = LAMP_GROUPS_CELLS * LAMP_GROUPS_CELLS * LAMP_GROUPS_CELLS * 2;
    public static final int GROUPS_AT = LAMP_GROUPS_AT + LAMP_GROUPS_WORDS;
    public static final int MOST_WORDS = GROUPS_AT + MOST_GROUPS * GROUP_WORDS;
    /**
     * How far around a box a ray still has to look at it, in blocks: a mob is drawn past its box, and a ray that passes
     * one closely is in the soft edge of its shadow (GRID_AROUND_MOVER and GRID_WIDEST in grid_rays.glsl).
     */
    static final float AROUND = 0.75f;
    /** No lamp shines further than this (the lighting module's MAX_LIGHT_RADIUS). */
    static final float LAMP_REACH = 16.0f;

    private static final int CELL = 4;
    /** Where the places of a group are that no box has: no ray gets that far. */
    private static final float NOWHERE = 1.0e30f;

    /** Relative to the corner of the camera's block. */
    public record Box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        Box inset() {
            float x = Math.min(INSET, (maxX - minX) * 0.25f);
            float y = Math.min(INSET, (maxY - minY) * 0.25f);
            float z = Math.min(INSET, (maxZ - minZ) * 0.25f);
            return new Box(minX + x, minY + y, minZ + z, maxX - x, maxY - y, maxZ - z);
        }
    }

    /** A mob: the box the game gives it, and the boxes that follow its shape if it has any (at most {@link #GROUP_SIZE}). */
    public record Body(Box whole, List<Box> parts) {
        public static Body of(Box whole) {
            return new Body(whole, List.of());
        }

        boolean isInParts() {
            return parts.size() > 1 && parts.size() <= GROUP_SIZE;
        }

        /** The box around the whole one and all parts. */
        Box around() {
            Box around = whole;
            for (Box part : parts) {
                around = new Box(Math.min(around.minX, part.minX), Math.min(around.minY, part.minY), Math.min(around.minZ, part.minZ),
                    Math.max(around.maxX, part.maxX), Math.max(around.maxY, part.maxY), Math.max(around.maxZ, part.maxZ));
            }
            return around;
        }
    }

    private MoverBoxes() {
    }

    /**
     * What the shader reads of the boxes.
     *
     * @param words  the two pictures and then the groups, or nothing without a box
     * @param groups how many groups there are
     * @param moved  a bit for each group with a mob in it that has moved lately
     * @param across a place's column in the picture for the sun or moon is its dot product with the first three numbers
     *               plus the fourth, and {@code along} gives its row the same way
     */
    public record Packed(int[] words, int groups, long moved, float[] across, float[] along) {
    }

    /** The same for mobs that are one box each. */
    public static Packed pack(List<Box> boxes, float toLightX, float toLightY, float toLightZ) {
        return packBodies(boxes.stream().map(Body::of).toList(), toLightX, toLightY, toLightZ);
    }

    /** With shadows from the sun or moon and from lamps. */
    public static Packed packBodies(List<Body> bodies, float toLightX, float toLightY, float toLightZ) {
        return packBodies(bodies, body -> true, true, true, toLightX, toLightY, toLightZ);
    }

    /**
     * Only the first {@link #MOST_IN_PARTS} mobs with parts are taken as those, and of the others the first
     * {@link #MOST_BOXES}, so the nearest go first. {@code toLight} is the unit vector towards the sun or moon. A light
     * that mobs cast no shadow from gets an empty picture, so that none of its rays looks at a box. {@code hasMoved} is
     * whether an answer that a ray found a few frames ago may be wrong by now because of a mob.
     */
    public static Packed packBodies(List<Body> bodies, Predicate<Body> hasMoved, boolean shadeSun, boolean shadeLamps, float toLightX, float toLightY, float toLightZ) {
        if (bodies.isEmpty()) {
            return new Packed(new int[0], 0, 0L, new float[4], new float[4]);
        }
        List<Body> inParts = new ArrayList<>();
        List<Body> taken = new ArrayList<>();
        for (Body body : bodies) {
            if (body.isInParts() && inParts.size() < MOST_IN_PARTS) {
                inParts.add(body);
            } else if (taken.size() < MOST_BOXES) {
                taken.add(body);
            }
        }
        taken.sort(Comparator.comparingLong(body -> place(body.whole())));
        int groups = (taken.size() + GROUP_SIZE - 1) / GROUP_SIZE;
        int[] words = new int[GROUPS_AT + (groups + inParts.size()) * GROUP_WORDS];
        float[] across = new float[4];
        float[] along = new float[4];
        List<Box> all = new ArrayList<>();
        taken.forEach(body -> all.add(body.whole()));
        inParts.forEach(body -> all.add(body.around()));
        int[] groupOf = new int[all.size()];
        for (int box = 0; box < groupOf.length; box++) {
            groupOf[box] = box < taken.size() ? box / GROUP_SIZE : groups + box - taken.size();
        }
        long moved = 0L;
        for (int body = 0; body < groupOf.length; body++) {
            boolean isInParts = body >= taken.size();
            if (hasMoved.test(isInParts ? inParts.get(body - taken.size()) : taken.get(body))) {
                moved |= 1L << groupOf[body];
            }
        }
        if (shadeSun) {
            drawFootprint(all, groupOf, toLightX, toLightY, toLightZ, words, across, along);
        }
        if (shadeLamps) {
            markLampCells(all, groupOf, words);
        }
        for (int body = 0; body < inParts.size(); body++) {
            int at = GROUPS_AT + (groups + body) * GROUP_WORDS;
            Box around = inParts.get(body).around().inset();
            put(words, at, around.minX, around.minY, around.minZ, around.maxX, around.maxY, around.maxZ);
            words[at + 6] = 1;
            List<Box> parts = inParts.get(body).parts();
            for (int member = 0; member < GROUP_SIZE; member++) {
                int boxAt = at + 8 + member * 6;
                if (member >= parts.size()) {
                    put(words, boxAt, NOWHERE, NOWHERE, NOWHERE, NOWHERE, NOWHERE, NOWHERE);
                    continue;
                }
                Box part = parts.get(member).inset();
                put(words, boxAt, part.minX, part.minY, part.minZ, part.maxX, part.maxY, part.maxZ);
            }
        }
        for (int group = 0; group < groups; group++) {
            int at = GROUPS_AT + group * GROUP_WORDS;
            List<Body> members = taken.subList(group * GROUP_SIZE, Math.min(taken.size(), (group + 1) * GROUP_SIZE));
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            float maxZ = Float.NEGATIVE_INFINITY;
            for (int member = 0; member < GROUP_SIZE; member++) {
                int boxAt = at + 8 + member * 6;
                if (member >= members.size()) {
                    put(words, boxAt, NOWHERE, NOWHERE, NOWHERE, NOWHERE, NOWHERE, NOWHERE);
                    continue;
                }
                Box box = members.get(member).whole().inset();
                put(words, boxAt, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
                minX = Math.min(minX, box.minX);
                minY = Math.min(minY, box.minY);
                minZ = Math.min(minZ, box.minZ);
                maxX = Math.max(maxX, box.maxX);
                maxY = Math.max(maxY, box.maxY);
                maxZ = Math.max(maxZ, box.maxZ);
            }
            put(words, at, minX, minY, minZ, maxX, maxY, maxZ);
        }
        return new Packed(words, groups + inParts.size(), moved, across, along);
    }

    /**
     * Sets the bits of every place of a plane across the light that a box, with {@link #AROUND} it, is in front of or
     * behind, and the bit of its group in the coarser picture. The plane is as large as it has to be for all boxes.
     */
    private static void drawFootprint(List<Box> boxes, int[] groupOf, float lightX, float lightY, float lightZ, int[] words, float[] across, float[] along) {
        // two directions across the light: one level, the other at right angles to both
        float level = (float) Math.sqrt(lightX * lightX + lightZ * lightZ);
        float[] u = level < 1.0e-4f ? new float[] {1.0f, 0.0f, 0.0f} : new float[] {lightZ / level, 0.0f, -lightX / level};
        float[] v = {lightY * u[2] - lightZ * u[1], lightZ * u[0] - lightX * u[2], lightX * u[1] - lightY * u[0]};
        float[][] spans = new float[boxes.size()][];
        float farthest = 1.0f;
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            float[] span = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE};
            for (int corner = 0; corner < 8; corner++) {
                float x = (corner & 1) == 0 ? box.minX : box.maxX;
                float y = (corner & 2) == 0 ? box.minY : box.maxY;
                float z = (corner & 4) == 0 ? box.minZ : box.maxZ;
                float atU = x * u[0] + y * u[1] + z * u[2];
                float atV = x * v[0] + y * v[1] + z * v[2];
                span[0] = Math.min(span[0], atU - AROUND);
                span[1] = Math.max(span[1], atU + AROUND);
                span[2] = Math.min(span[2], atV - AROUND);
                span[3] = Math.max(span[3], atV + AROUND);
            }
            spans[i] = span;
            for (float edge : span) {
                farthest = Math.max(farthest, Math.abs(edge));
            }
        }
        float cellsPerBlock = FOOTPRINT_SIZE / (2.0f * farthest * 1.001f);
        float middle = FOOTPRINT_SIZE * 0.5f;
        for (int box = 0; box < spans.length; box++) {
            float[] span = spans[box];
            int group = groupOf[box];
            int firstColumn = footprintCell(span[0] * cellsPerBlock + middle);
            int lastColumn = footprintCell(span[1] * cellsPerBlock + middle);
            int lastRow = footprintCell(span[3] * cellsPerBlock + middle);
            for (int row = footprintCell(span[2] * cellsPerBlock + middle); row <= lastRow; row++) {
                for (int column = firstColumn; column <= lastColumn; column++) {
                    words[row * (FOOTPRINT_SIZE / 32) + (column >> 5)] |= 1 << (column & 31);
                    int square = row / SUN_GROUPS_CELL * SUN_GROUPS_SIZE + column / SUN_GROUPS_CELL;
                    words[SUN_GROUPS_AT + square * 2 + (group >> 5)] |= 1 << (group & 31);
                }
            }
        }
        for (int axis = 0; axis < 3; axis++) {
            across[axis] = u[axis] * cellsPerBlock;
            along[axis] = v[axis] * cellsPerBlock;
        }
        across[3] = middle;
        along[3] = middle;
    }

    private static int footprintCell(float at) {
        return Math.clamp((int) Math.floor(at), 0, FOOTPRINT_SIZE - 1);
    }

    /** A lamp in a cell without its bit has no box within its reach, so none of its rays can meet one. */
    private static void markLampCells(List<Box> boxes, int[] groupOf, int[] words) {
        float reach = LAMP_REACH + AROUND;
        for (int index = 0; index < boxes.size(); index++) {
            Box box = boxes.get(index);
            markLampGroups(box, groupOf[index], words);
            int lastX = lampCell(box.maxX + reach);
            int lastY = lampCell(box.maxY + reach);
            int lastZ = lampCell(box.maxZ + reach);
            for (int y = lampCell(box.minY - reach); y <= lastY; y++) {
                for (int z = lampCell(box.minZ - reach); z <= lastZ; z++) {
                    for (int x = lampCell(box.minX - reach); x <= lastX; x++) {
                        int cell = x | z * LAMP_CELLS | y * LAMP_CELLS * LAMP_CELLS;
                        words[FOOTPRINT_WORDS + (cell >> 5)] |= 1 << (cell & 31);
                    }
                }
            }
        }
    }

    /** The same in finer cells near the camera, with the group's own bit. */
    private static void markLampGroups(Box box, int group, int[] words) {
        float reach = LAMP_REACH + AROUND;
        int lastX = Math.min(lampGroupsCell(box.maxX + reach), LAMP_GROUPS_CELLS - 1);
        int lastY = Math.min(lampGroupsCell(box.maxY + reach), LAMP_GROUPS_CELLS - 1);
        int lastZ = Math.min(lampGroupsCell(box.maxZ + reach), LAMP_GROUPS_CELLS - 1);
        for (int y = Math.max(lampGroupsCell(box.minY - reach), 0); y <= lastY; y++) {
            for (int z = Math.max(lampGroupsCell(box.minZ - reach), 0); z <= lastZ; z++) {
                for (int x = Math.max(lampGroupsCell(box.minX - reach), 0); x <= lastX; x++) {
                    int cell = x + (z + y * LAMP_GROUPS_CELLS) * LAMP_GROUPS_CELLS;
                    words[LAMP_GROUPS_AT + cell * 2 + (group >> 5)] |= 1 << (group & 31);
                }
            }
        }
    }

    /** Not held within the cells there are: a box may be outside of them. */
    private static int lampGroupsCell(float position) {
        return (int) Math.floor(position / LAMP_GROUPS_CELL) + LAMP_GROUPS_CELLS / 2;
    }

    private static int lampCell(float position) {
        return Math.clamp((int) Math.floor(position / LAMP_CELL) + LAMP_CELLS / 2, 0, LAMP_CELLS - 1);
    }

    private static void put(int[] words, int at, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        words[at] = Float.floatToRawIntBits(minX);
        words[at + 1] = Float.floatToRawIntBits(minY);
        words[at + 2] = Float.floatToRawIntBits(minZ);
        words[at + 3] = Float.floatToRawIntBits(maxX);
        words[at + 4] = Float.floatToRawIntBits(maxY);
        words[at + 5] = Float.floatToRawIntBits(maxZ);
    }

    /** Boxes in the same few blocks get numbers next to each other: the bits of the three cell coordinates in turn. */
    private static long place(Box box) {
        long x = cell((box.minX + box.maxX) * 0.5f);
        long y = cell((box.minY + box.maxY) * 0.5f);
        long z = cell((box.minZ + box.maxZ) * 0.5f);
        long place = 0L;
        for (int bit = 0; bit < 16; bit++) {
            place |= (x >> bit & 1L) << 3 * bit | (z >> bit & 1L) << 3 * bit + 1 | (y >> bit & 1L) << 3 * bit + 2;
        }
        return place;
    }

    private static long cell(float position) {
        return Math.clamp((long) Math.floor(position / CELL) + (1 << 15), 0L, (1L << 16) - 1L);
    }
}
