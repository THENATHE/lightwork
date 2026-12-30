package com.thenathe.litelights.render.gridrays;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The shapes rays are tested against inside a block that isn't a plain cube, as the grid keeps them
 * ({@link GridFormat}): each kind is a list of flat faces, taken from the block's model, or of boxes. A face has a
 * mask of the holes in its texture. Kinds with the same shapes and holes that the wind moves alike are one kind, whatever
 * block they belong to, and so are masks with the same bits.
 *
 * <p>Tables can go on from the end of others, for kinds that are only known once a world has them ({@link SharedKinds}):
 * the numbers they give out are those of both as if they were one, and the words they have are only their own.
 */
public final class KindTables {
    /** A flat face with four corners, of which three are given: it spans from {@code corner} along both edges. */
    public record Face(float[] corner, float[] alongU, float[] alongV, float[] texel, float[] texelAlongU, float[] texelAlongV, int mask) {
    }

    public record Box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    }

    /** The texels of a texture that block light. */
    public record Alpha(int width, int height, boolean[] opaque) {
        boolean isOpaque(int x, int y) {
            return opaque[Math.clamp(x, 0, width - 1) + Math.clamp(y, 0, height - 1) * width];
        }
    }

    /** How much of a face's texture blocks light. */
    public enum Cover { NONE, SOME, ALL }

    private static final int MASK_IN_SHAPE = 18;

    private final IntArrayList kinds = new IntArrayList();
    private final IntArrayList shapes = new IntArrayList();
    private final IntArrayList masks = new IntArrayList();
    private final Map<List<Integer>, Integer> kindByShapes = new HashMap<>();
    private final Map<List<Integer>, Integer> maskByBits = new HashMap<>();
    private final int mostShapes;
    /** How much the tables before these have: kinds, shapes, and words of masks. */
    private final int kindsBefore;
    private final int shapesBefore;
    private final int maskWordsBefore;

    public KindTables() {
        this(GridFormat.MOST_SHAPES_PER_KIND, 0, 0, 0);
        // a face without holes names mask 0
        masks.add(0);
    }

    private KindTables(int mostShapes, int kindsBefore, int shapesBefore, int maskWordsBefore) {
        this.mostShapes = mostShapes;
        this.kindsBefore = kindsBefore;
        this.shapesBefore = shapesBefore;
        this.maskWordsBefore = maskWordsBefore;
    }

    /** Tables that go on from the end of others with these words, for kinds of up to {@code mostShapes} shapes. */
    static KindTables after(int[] kindWords, int[] shapeWords, int[] maskWords, int mostShapes) {
        return new KindTables(mostShapes, kindWords.length / GridFormat.KIND_WORDS, shapeWords.length / GridFormat.SHAPE_WORDS, maskWords.length);
    }

    /**
     * The words of these kinds with empty ones after them, until there are {@code count}. After a resource reload the
     * sections still have records from before it until they are built again, and those name kinds by the old numbers.
     * If there are fewer kinds now, such a number has to find a kind without shapes, not whatever lies behind the table.
     */
    static int[] padded(int[] kindWords, int count) {
        return Arrays.copyOf(kindWords, Math.max(kindWords.length, count * GridFormat.KIND_WORDS));
    }

    /** Where the mask of a texture is, for {@link Face#mask}. */
    public int mask(Alpha alpha) {
        int[] words = new int[1 + (alpha.width() * alpha.height() + 31) / 32];
        words[0] = alpha.width() | alpha.height() << 16;
        for (int texel = 0; texel < alpha.width() * alpha.height(); texel++) {
            if (alpha.opaque()[texel]) {
                words[1 + (texel >> 5)] |= 1 << (texel & 31);
            }
        }
        List<Integer> key = IntArrayList.wrap(words);
        Integer known = maskByBits.get(key);
        if (known != null) {
            return known;
        }
        int at = maskWordsBefore + masks.size();
        masks.addElements(masks.size(), words);
        maskByBits.put(key, at);
        return at;
    }

    /** Whether the texels a face shows are all opaque, all holes or some of each. The face's texels are those of {@code alpha}. */
    public static Cover cover(Alpha alpha, float[] texel, float[] texelAlongU, float[] texelAlongV) {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            float x = texel[0] + ((corner & 1) != 0 ? texelAlongU[0] : 0.0f) + ((corner & 2) != 0 ? texelAlongV[0] : 0.0f);
            float y = texel[1] + ((corner & 1) != 0 ? texelAlongU[1] : 0.0f) + ((corner & 2) != 0 ? texelAlongV[1] : 0.0f);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        boolean anyOpaque = false;
        boolean anyHole = false;
        for (int y = (int) Math.floor(minY + 0.01f); y < (int) Math.ceil(maxY - 0.01f); y++) {
            for (int x = (int) Math.floor(minX + 0.01f); x < (int) Math.ceil(maxX - 0.01f); x++) {
                if (alpha.isOpaque(x, y)) {
                    anyOpaque = true;
                } else {
                    anyHole = true;
                }
            }
        }
        return anyHole ? (anyOpaque ? Cover.SOME : Cover.NONE) : Cover.ALL;
    }

    /**
     * The number of the kind with these shapes, or -1 if they are none, more than a kind can have, or more kinds than
     * the grid can name. Faces that lie on each other, such as the two sides of a plant's leaf, count once.
     */
    public int kind(List<Face> faces, List<Box> boxes) {
        return kind(faces, boxes, 0);
    }

    /** The same for a plant. {@code sway} is how the wind moves it, one of {@link GridFormat#KIND_SWAYS_AS_GRASS} and those after it. */
    public int kind(List<Face> faces, List<Box> boxes, int sway) {
        List<Face> kept = new ArrayList<>();
        Set<List<Integer>> seen = new HashSet<>();
        boolean hasHoles = false;
        for (Face face : faces) {
            if (seen.add(placeOf(face)) && hasArea(face)) {
                kept.add(face);
                hasHoles |= face.mask() != 0;
            }
        }
        boolean isCube = boxes.isEmpty() && inOrderOfSides(kept);

        IntArrayList words = new IntArrayList();
        float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (Face face : kept) {
            write(face, words);
            for (int corner = 0; corner < 4; corner++) {
                for (int axis = 0; axis < 3; axis++) {
                    float at = cornerOf(face, corner, axis);
                    low[axis] = Math.min(low[axis], at);
                    high[axis] = Math.max(high[axis], at);
                }
            }
        }
        for (Box box : boxes) {
            float[] numbers = {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()};
            for (int i = 0; i < GridFormat.SHAPE_WORDS - 1; i++) {
                words.add(Float.floatToRawIntBits(i < numbers.length ? numbers[i] : 0.0f));
            }
            words.add(GridFormat.SHAPE_IS_BOX);
            for (int axis = 0; axis < 3; axis++) {
                low[axis] = Math.min(low[axis], numbers[axis]);
                high[axis] = Math.max(high[axis], numbers[axis + 3]);
            }
        }
        int count = kept.size() + boxes.size();
        if (count == 0 || count > mostShapes) {
            return -1;
        }
        List<Integer> key = new ArrayList<>(words);
        key.add(sway);
        Integer known = kindByShapes.get(key);
        if (known != null) {
            return known;
        }
        int kind = kindsBefore + kinds.size() / GridFormat.KIND_WORDS;
        if (kind >= GridFormat.MOST_KINDS) {
            return -1;
        }
        kinds.add(shapesBefore + shapes.size() / GridFormat.SHAPE_WORDS);
        kinds.add(count | (isCube ? GridFormat.KIND_IS_CUBE : 0) | (hasHoles ? GridFormat.KIND_HAS_HOLES : 0) | sway);
        // outwards, so that rounding never cuts a shape
        float margin = 1.0f / GridFormat.BOUNDS_SCALE;
        kinds.add(GridFormat.packBounds(low[0] - margin, low[1] - margin, low[2] - margin));
        kinds.add(GridFormat.packBounds(high[0] + margin, high[1] + margin, high[2] + margin));
        shapes.addAll(words);
        kindByShapes.put(key, kind);
        return kind;
    }

    private static float cornerOf(Face face, int corner, int axis) {
        return face.corner()[axis] + ((corner & 1) != 0 ? face.alongU()[axis] : 0.0f) + ((corner & 2) != 0 ? face.alongV()[axis] : 0.0f);
    }

    /**
     * Whether these are six faces that each close one side of the block, as those of leaves do. It puts them in the
     * order of {@link GridFormat#side} then: a ray through such a block can only meet the face it comes in by and the
     * one it leaves by, and finds both by their number.
     */
    private static boolean inOrderOfSides(List<Face> faces) {
        if (faces.size() != GridFormat.SIDES) {
            return false;
        }
        Face[] bySide = new Face[GridFormat.SIDES];
        for (Face face : faces) {
            int side = sideClosedBy(face);
            if (side < 0 || bySide[side] != null || reachesPastItsBlock(face)) {
                return false;
            }
            bySide[side] = face;
        }
        faces.clear();
        faces.addAll(Arrays.asList(bySide));
        return true;
    }

    private static boolean reachesPastItsBlock(Face face) {
        for (int corner = 0; corner < 4; corner++) {
            for (int axis = 0; axis < 3; axis++) {
                float at = cornerOf(face, corner, axis);
                if (at < -1.0e-3f || at > 1.0f + 1.0e-3f) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The side of the block that a face covers from edge to edge, as {@link GridFormat#side} counts them, or -1. */
    static int sideClosedBy(Face face) {
        for (int axis = 0; axis < 3; axis++) {
            for (int more = 0; more < 2; more++) {
                if (closes(face, axis, more)) {
                    return GridFormat.side(axis, more == 1);
                }
            }
        }
        return -1;
    }

    private static boolean closes(Face face, int axis, int side) {
        float edge = 1.0e-3f;
        for (int i = 0; i < 3; i++) {
            float low = Float.MAX_VALUE;
            float high = -Float.MAX_VALUE;
            for (int corner = 0; corner < 4; corner++) {
                low = Math.min(low, cornerOf(face, corner, i));
                high = Math.max(high, cornerOf(face, corner, i));
            }
            boolean fits = i == axis
                ? Math.abs(low - side) < edge && Math.abs(high - side) < edge
                : low < edge && high > 1.0f - edge;
            if (!fits) {
                return false;
            }
        }
        return true;
    }

    /** The corners of a face in an order that doesn't depend on which of them it was given by, to a 1024th of a block. */
    private static List<Integer> placeOf(Face face) {
        long[] corners = new long[4];
        for (int corner = 0; corner < 4; corner++) {
            long packed = 0L;
            for (int axis = 0; axis < 3; axis++) {
                float at = face.corner()[axis] + ((corner & 1) != 0 ? face.alongU()[axis] : 0.0f) + ((corner & 2) != 0 ? face.alongV()[axis] : 0.0f);
                packed = packed << 20 | Math.round((at + 8.0f) * 1024.0f) & 0xFFFFF;
            }
            corners[corner] = packed;
        }
        Arrays.sort(corners);
        List<Integer> place = new ArrayList<>(8);
        for (long corner : corners) {
            place.add((int) corner);
            place.add((int) (corner >>> 32));
        }
        return place;
    }

    private static boolean hasArea(Face face) {
        float[] normal = cross(face.alongU(), face.alongV());
        return normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2] >= 1.0e-10f;
    }

    /**
     * A point of the face's plane is {@code s} of the way along one edge and {@code t} along the other. The shader gets
     * both as dot products with the two vectors worked out here.
     */
    private static void write(Face face, IntArrayList words) {
        float[] u = face.alongU();
        float[] v = face.alongV();
        float[] normal = cross(u, v);
        float area = normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2];
        float[] toS = cross(v, normal);
        float[] toT = cross(normal, u);
        put(words, face.corner());
        put(words, normal);
        put(words, toS[0] / area, toS[1] / area, toS[2] / area);
        put(words, toT[0] / area, toT[1] / area, toT[2] / area);
        put(words, face.texel());
        put(words, face.texelAlongU());
        put(words, face.texelAlongV());
        words.add(face.mask());
        words.add(0);
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static void put(IntArrayList words, float... numbers) {
        for (float number : numbers) {
            words.add(Float.floatToRawIntBits(number));
        }
    }

    /** Whether a kind is six faces that close its block, some with holes: leaves. */
    static boolean isCubeWithHoles(int[] kindWords, int kind) {
        int both = GridFormat.KIND_IS_CUBE | GridFormat.KIND_HAS_HOLES;
        return (kindWords[kind * GridFormat.KIND_WORDS + 1] & both) == both;
    }

    /** Whether a kind is faces with holes that don't close its block, as those of grass, flowers and bars are. */
    static boolean isLooseWithHoles(int[] kindWords, int kind) {
        int both = GridFormat.KIND_IS_CUBE | GridFormat.KIND_HAS_HOLES;
        return (kindWords[kind * GridFormat.KIND_WORDS + 1] & both) == GridFormat.KIND_HAS_HOLES;
    }

    /**
     * That rays which go by these tables stay inside of them. The shaders follow addresses, so nothing else would stop
     * them, and a read past the end of a buffer can take the graphics card down.
     */
    void check() {
        int shapeCount = shapes.size() / GridFormat.SHAPE_WORDS;
        for (int at = 0; at < kinds.size(); at += GridFormat.KIND_WORDS) {
            int first = kinds.getInt(at) - shapesBefore;
            int count = kinds.getInt(at + 1) & GridFormat.KIND_COUNT_MASK;
            if (first < 0 || count > mostShapes || first + count > shapeCount) {
                throw new IllegalStateException("Kind " + at / GridFormat.KIND_WORDS + " has shapes " + first + " to " + (first + count) + " of " + shapeCount);
            }
        }
        for (int shape = 0; shape < shapeCount; shape++) {
            int named = shapes.getInt(shape * GridFormat.SHAPE_WORDS + MASK_IN_SHAPE);
            int mask = named - maskWordsBefore;
            int size = mask < 0 || mask >= masks.size() ? 0 : masks.getInt(mask);
            int words = 1 + ((size & 0xFFFF) * (size >>> 16) + 31) / 32;
            if (named != 0 && (size == 0 || mask + words > masks.size())) {
                throw new IllegalStateException("Shape " + shape + " has its holes at word " + mask + " of " + masks.size());
            }
        }
    }

    /** Whether faces and boxes are more than one kind can have. Faces that lie on each other count once. */
    boolean isTooMuch(List<Face> faces, List<Box> boxes) {
        return faces.stream().filter(KindTables::hasArea).map(KindTables::placeOf).distinct().count() + boxes.size() > mostShapes;
    }

    /** The words that came after those of an earlier call, or after the {@link #beginning}. */
    Added addedSince(Added from) {
        return new Added(from.kindsEnd(), wordsFrom(kinds, from.kindsEnd() - kindsBefore * GridFormat.KIND_WORDS),
            from.shapesEnd(), wordsFrom(shapes, from.shapesEnd() - shapesBefore * GridFormat.SHAPE_WORDS),
            from.masksEnd(), wordsFrom(masks, from.masksEnd() - maskWordsBefore));
    }

    /** No words, where the first of these tables go. */
    Added beginning() {
        return new Added(kindsBefore * GridFormat.KIND_WORDS, new int[0], shapesBefore * GridFormat.SHAPE_WORDS, new int[0], maskWordsBefore, new int[0]);
    }

    private static int[] wordsFrom(IntArrayList words, int from) {
        return Arrays.copyOfRange(words.elements(), from, words.size());
    }

    /** Words for the graphics card's copy of the tables, each sort of them with the place of its first. */
    record Added(int kindsAt, int[] kinds, int shapesAt, int[] shapes, int masksAt, int[] masks) {
        int kindsEnd() {
            return kindsAt + kinds.length;
        }

        int shapesEnd() {
            return shapesAt + shapes.length;
        }

        int masksEnd() {
            return masksAt + masks.length;
        }
    }

    int shapeWordCount() {
        return shapes.size();
    }

    public int kindCount() {
        return kinds.size() / GridFormat.KIND_WORDS;
    }

    public int[] kindWords() {
        return kinds.isEmpty() ? new int[GridFormat.KIND_WORDS] : kinds.toIntArray();
    }

    public int[] shapeWords() {
        return shapes.isEmpty() ? new int[GridFormat.SHAPE_WORDS] : shapes.toIntArray();
    }

    public int[] maskWords() {
        return masks.toIntArray();
    }
}
