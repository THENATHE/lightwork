package com.thenathe.litelights.render.gridrays;

/**
 * How the block grid is laid out in the graphics card's memory. {@code litelights:grid_rays.glsl} reads
 * the same numbers, so a change here is a change there.
 *
 * <p>The grid has two levels. A table has two words for every chunk section around the camera, which say
 * that the section is all air or all solid or where its record is. A record has four bits for every block:
 * solid, "special", or how many blocks around it are empty in every direction, which is how far a ray may
 * jump from there. Blocks that are neither air nor a full solid cube are special: they have a bit more and a
 * word that names their kind, the shape that rays are tested against. Leaves and plants are special blocks with
 * values of their own, so that a ray which doesn't care for their shapes knows them without reading further.
 *
 * <p>What a ray needs to get to the table is in the frame's uniform block ({@link BlockGrid.Frame}), so a ray's
 * first read from memory is the section it starts in.
 */
public final class GridFormat {
    /** The lowest two bits of a table entry's first word. With a record, the rest of both words is its address. */
    public static final int EMPTY = 0;
    public static final int SOLID = 1;
    public static final int RECORD = 2;
    public static final int RECORD_WITH_SPECIALS = 3;
    public static final int TABLE_WORDS = 2;
    /**
     * An address is kept in this many bits, and the second word has room above them. The bits above are all copies of
     * the highest one kept, as they are in every address a processor of today hands out, also those from the top of
     * the range that some drivers use.
     */
    public static final int ADDRESS_BITS = 48;
    /**
     * In the second word, from bit {@link #FLAGS_SHIFT}: the section on that side has blocks in the layer that
     * touches this one. In the order -x, +x, -y, +y, -z, +z, which is {@code axis * 2 + (towards more ? 1 : 0)}.
     */
    public static final int FLAGS_SHIFT = 16;
    public static final int SIDES = 6;
    /** After the sides: no section above this one in its column has anything, nor do those beside them. */
    public static final int OPEN_ABOVE = 1 << SIDES;

    /** A page of records is one buffer. */
    public static final int PAGE_BITS = 22;
    public static final int PAGE_WORDS = 1 << PAGE_BITS;
    public static final int MOST_PAGES = 128;

    public static final int BLOCKS = 4096;
    /** A block's four bits. From {@link #FIRST_CLEAR} on, the value less that is how many blocks are empty around it. */
    public static final int BLOCK_SOLID = 0;
    public static final int BLOCK_SPECIAL = 1;
    /** Special blocks that a ray from far away takes for a solid cube: six faces that close their block, with holes. */
    public static final int BLOCK_LEAVES = 2;
    /** Special blocks that a ray from far away takes for nothing: faces with holes that nobody bumps into. */
    public static final int BLOCK_PLANT = 3;
    public static final int FIRST_CLEAR = 4;
    public static final int MOST_CLEAR = 15 - FIRST_CLEAR;
    public static final int BLOCKS_AT = 0;
    public static final int SPECIAL_AT = BLOCKS_AT + BLOCKS / 8;
    /** How many special blocks come before each word of the special bits, two counts of 16 bits to a word. */
    public static final int RANKS_AT = SPECIAL_AT + BLOCKS / 32;
    public static final int ENTRIES_AT = RANKS_AT + BLOCKS / 64;
    public static final int WORDS_WITHOUT_SPECIALS = SPECIAL_AT;

    /**
     * A special block's word: its kind, then how far its model is moved (grass, flowers), in 60ths of a block. The game moves
     * plants sideways by whole 30ths from a quarter of a block on, which 60ths have exactly. A ray starts so close in front of
     * a blade that with one a 100th of a block beside its place, some plants would shade themselves.
     */
    public static final int KIND_BITS = 14;
    public static final int MOST_KINDS = 1 << KIND_BITS;
    public static final int SHIFT_BITS = 6;
    public static final int SHIFT_STEPS_PER_BLOCK = 60;

    /** What the section builder is told about a block. Kinds start at {@link #FIRST_KIND_CODE}. */
    public static final int CODE_NOTHING = 0;
    public static final int CODE_SOLID = 1;
    public static final int FIRST_KIND_CODE = 2;

    public static final int KIND_WORDS = 4;
    /**
     * Beside the count of a kind's shapes, in the same word. A cube has six faces that close the sides of its block,
     * in the order of {@link #FLAGS_SHIFT}'s sides, so a ray only looks at the one it comes in by and the one it leaves by.
     */
    public static final int KIND_IS_CUBE = 1 << 16;
    /** Some face of the kind has holes in its texture. Such a kind's shadow keeps hard edges. */
    public static final int KIND_HAS_HOLES = 1 << 17;
    /**
     * How the wind moves a kind, for a pass that only sees where a plant was drawn and asks where it stands without
     * wind: with grass or with other plants, each of which has a row, and from the height of a block on if it is the
     * upper half of a tall one. None of the first two for what stands still.
     */
    public static final int KIND_SWAYS_AS_GRASS = 1 << 18;
    public static final int KIND_SWAYS_AS_PLANT = 1 << 19;
    public static final int KIND_IS_UPPER_HALF = 1 << 20;
    public static final int KIND_COUNT_MASK = 0xFFFF;
    public static final int SHAPE_WORDS = 20;
    /** In a shape's last word: the shape is a box from its first three numbers to its next three, not a flat face. */
    public static final int SHAPE_IS_BOX = 1;
    /** A kind with more faces than this is tested as the boxes of its outline. */
    public static final int MOST_SHAPES_PER_KIND = 48;
    /** The same for a space that several small blocks share, which has the faces of them all. No kind has more than this. */
    public static final int MOST_SHAPES_PER_SPACE = 128;
    /** A kind's bounds are kept as (position + 1) * 256 in ten bits each, so they reach from one block below the block to two above. */
    public static final float BOUNDS_SCALE = 256.0f;

    /** The grid's header: the addresses of what only some rays read, two words each. */
    public static final int HEADER_KINDS = 0;
    public static final int HEADER_SHAPES = 2;
    public static final int HEADER_MASKS = 4;
    public static final int HEADER_MOVERS = 6;
    public static final int HEADER_WORDS = 16;

    /** Which lights the boxes of things that move are in the way of. */
    public static final int MOVERS_SHADE_SUN = 1;
    public static final int MOVERS_SHADE_LAMPS = 2;

    private GridFormat() {
    }

    public static int blockIndex(int x, int y, int z) {
        return x | z << 4 | y << 8;
    }

    /** Which side of a block or section lies towards less or more along an axis (0 x, 1 y, 2 z). */
    public static int side(int axis, boolean towardsMore) {
        return axis * 2 + (towardsMore ? 1 : 0);
    }

    /** Whether the table can name an address: one that its lowest {@link #ADDRESS_BITS} bits say all of. */
    public static boolean fitsInTable(long address) {
        return address << Long.SIZE - ADDRESS_BITS >> Long.SIZE - ADDRESS_BITS == address;
    }

    /** The two words of a section with a record, without the flags: {@code address} is that of the record's first word. */
    public static long tableEntry(long address, boolean hasSpecials) {
        return address & (1L << ADDRESS_BITS) - 1L | (hasSpecials ? RECORD_WITH_SPECIALS : RECORD);
    }

    /** The address in a table entry, which is what the shader makes of it. */
    public static long addressOf(long tableEntry) {
        return (tableEntry & ~3L) << Long.SIZE - ADDRESS_BITS >> Long.SIZE - ADDRESS_BITS;
    }

    public static boolean hasRecord(long tableEntry) {
        return (tableEntry & RECORD) != 0;
    }

    public static int specialEntry(int kind, float shiftX, float shiftY, float shiftZ) {
        return kind | packShift(shiftX) << KIND_BITS | packShift(shiftZ) << KIND_BITS + SHIFT_BITS | packShift(shiftY) << KIND_BITS + 2 * SHIFT_BITS;
    }

    private static int packShift(float blocks) {
        int steps = Math.clamp(Math.round(blocks * SHIFT_STEPS_PER_BLOCK), -32, 31);
        return steps & (1 << SHIFT_BITS) - 1;
    }

    public static int packBounds(float x, float y, float z) {
        return packBound(x) | packBound(y) << 10 | packBound(z) << 20;
    }

    private static int packBound(float position) {
        return Math.clamp(Math.round((position + 1.0f) * BOUNDS_SCALE), 0, 1023);
    }
}
