package com.thenathe.headroom.meshterrain;

import com.thenathe.litelights.api.MovingTextures;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/**
 * Cuts a section's faces into meshlets and works out what the graphics card needs to leave one out: the box around its
 * corners, and a cone that all of its faces look into. The faces stay where they are in Sodium's buffer, so Sodium can still
 * draw them too.
 *
 * <p>The words of a meshlet:
 * <ol>
 * <li>the lowest x and, in the upper half, y of its box, in steps of 1/2048 of a block from 8 blocks below the section's corner
 * <li>the lowest z, and the highest x
 * <li>the highest y and z, both rounded down, so the box ends one step above them
 * <li>the cone: its axis, and the sine of its half angle or 1 for no cone, as four signed bytes
 * <li>the first face, counted from the section's first, then from bit 24 the number of faces less one, and from bit 29 how
 * the terrain shaders move them, the highest value of {@link MovingTextures} among them
 * </ol>
 */
final class MeshletBuilder {
    static final int QUADS = 32;
    static final int WORDS = 5;
    static final int VERTEX_BYTES = 20;
    static final int QUAD_BYTES = 4 * VERTEX_BYTES;

    /** Of the word with the first face. */
    private static final int COUNT_SHIFT = 24;
    private static final int MOTION_SHIFT = 29;
    /** Where the place in the texture is in a vertex. Its lower 15 bits of each half count, the highest one is something else. */
    private static final int TEXTURE_OFFSET = 12;
    private static final int TEXTURE_BITS = 15;

    private static final int MAX_QUADS_IN_SECTION = 1 << 24;
    private static final int NO_CONE = 127;
    /** Positions have 20 bits, boxes 16. */
    private static final int BOX_SHIFT = 4;

    private final ByteBuffer vertices;
    private final int[] words;
    private int written;

    // of the meshlet being made
    private final int[] low = new int[3];
    private final int[] high = new int[3];
    /** Up to two unit normals for each face, one for each triangle that isn't just a line. */
    private final double[] normals = new double[QUADS * 2 * 3];
    private int normalCount;
    private final int[][] corners = new int[4][3];

    private MeshletBuilder(ByteBuffer vertices, int meshletCount) {
        this.vertices = vertices.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        this.words = new int[meshletCount * WORDS];
    }

    /**
     * {@code vertices} is a section's mesh in Sodium's format. {@code segments} has pairs of a number of vertices and the
     * direction they face, in the order of the mesh. No meshlet has faces of two segments, as faces in one direction are the
     * ones that can be left out together.
     *
     * <p>Without {@code moving}, every face may move, until {@link #findMotion}.
     */
    static Meshlets build(ByteBuffer vertices, int[] segments, MovingTextures.@Nullable Grid moving) {
        int quadCount = vertices.remaining() / QUAD_BYTES;
        int meshletCount = 0;
        int inSegments = 0;
        for (int i = 0; i < segments.length; i += 2) {
            int quads = segments[i] / 4;
            inSegments += quads;
            meshletCount += (quads + QUADS - 1) / QUADS;
        }
        if (inSegments != quadCount || vertices.remaining() % QUAD_BYTES != 0 || quadCount > MAX_QUADS_IN_SECTION) {
            throw new IllegalArgumentException("A mesh of " + vertices.remaining() + " bytes with segments " + Arrays.toString(segments));
        }

        MeshletBuilder builder = new MeshletBuilder(vertices, meshletCount);
        int[] meshletSegments = new int[segments.length];
        int firstQuad = 0;
        for (int i = 0; i < segments.length; i += 2) {
            int end = firstQuad + segments[i] / 4;
            while (firstQuad < end) {
                int count = Math.min(QUADS, end - firstQuad);
                builder.addMeshlet(firstQuad, count);
                firstQuad += count;
            }
            meshletSegments[i] = builder.written / WORDS;
            meshletSegments[i + 1] = segments[i + 1];
        }

        int[] textures = new int[quadCount];
        for (int quad = 0; quad < quadCount; quad++) {
            textures[quad] = builder.middleOfTexture(quad);
        }
        Meshlets meshlets = new Meshlets(builder.words, quadCount, meshletSegments, textures);
        return moving == null ? meshlets : findMotion(meshlets, moving);
    }

    /** The same meshlets, which now say how they move. Those of {@code meshlets} are changed. */
    static Meshlets findMotion(Meshlets meshlets, MovingTextures.Grid moving) {
        int[] words = meshlets.words();
        for (int last = WORDS - 1; last < words.length; last += WORDS) {
            int range = words[last] & (1 << MOTION_SHIFT) - 1;
            int firstQuad = range & MAX_QUADS_IN_SECTION - 1;
            int motion = MovingTextures.STILL;
            for (int quad = firstQuad; quad <= firstQuad + (range >>> COUNT_SHIFT); quad++) {
                int texture = meshlets.textures()[quad];
                motion = Math.max(motion, moving.at((texture & 0xFFFF) / (float) (1 << TEXTURE_BITS), (texture >>> 16) / (float) (1 << TEXTURE_BITS)));
            }
            words[last] = range | motion << MOTION_SHIFT;
        }
        return new Meshlets(words, meshlets.quadCount(), meshlets.segments(), null);
    }

    private int middleOfTexture(int quad) {
        int u = 0;
        int v = 0;
        for (int i = 0; i < 4; i++) {
            int place = vertices.getInt(vertices.position() + quad * QUAD_BYTES + i * VERTEX_BYTES + TEXTURE_OFFSET);
            u += place & (1 << TEXTURE_BITS) - 1;
            v += place >>> 16 & (1 << TEXTURE_BITS) - 1;
        }
        return u / 4 | v / 4 << 16;
    }

    private void addMeshlet(int firstQuad, int count) {
        Arrays.fill(low, Integer.MAX_VALUE);
        Arrays.fill(high, 0);
        normalCount = 0;
        for (int quad = firstQuad; quad < firstQuad + count; quad++) {
            addQuad(vertices.position() + quad * QUAD_BYTES);
        }
        words[written++] = low[0] >> BOX_SHIFT | low[1] >> BOX_SHIFT << 16;
        words[written++] = low[2] >> BOX_SHIFT | high[0] >> BOX_SHIFT << 16;
        words[written++] = high[1] >> BOX_SHIFT | high[2] >> BOX_SHIFT << 16;
        words[written++] = makeCone();
        words[written++] = firstQuad | count - 1 << COUNT_SHIFT | MovingTextures.HANGS << MOTION_SHIFT;
    }

    private void addQuad(int start) {
        for (int i = 0; i < 4; i++) {
            int[] corner = corners[i];
            int coarse = vertices.getInt(start + i * VERTEX_BYTES);
            int fine = vertices.getInt(start + i * VERTEX_BYTES + 4);
            for (int axis = 0; axis < 3; axis++) {
                corner[axis] = (coarse >>> axis * 10 & 0x3FF) << 10 | fine >>> axis * 10 & 0x3FF;
                low[axis] = Math.min(low[axis], corner[axis]);
                high[axis] = Math.max(high[axis], corner[axis]);
            }
        }
        // the two triangles that Sodium's index buffer makes of it
        addNormal(corners[0], corners[1], corners[2]);
        addNormal(corners[2], corners[3], corners[0]);
    }

    private void addNormal(int[] a, int[] b, int[] c) {
        double x = cross(a, b, c, 1, 2);
        double y = cross(a, b, c, 2, 0);
        double z = cross(a, b, c, 0, 1);
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length > 0) {
            int first = normalCount++ * 3;
            normals[first] = x / length;
            normals[first + 1] = y / length;
            normals[first + 2] = z / length;
        }
    }

    private static double cross(int[] a, int[] b, int[] c, int first, int second) {
        return (double) (b[first] - a[first]) * (c[second] - a[second]) - (double) (b[second] - a[second]) * (c[first] - a[first]);
    }

    private int makeCone() {
        double[] axis = new double[3];
        for (int i = 0; i < normalCount * 3; i++) {
            axis[i % 3] += normals[i];
        }
        double length = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        int packed = NO_CONE << 24;
        if (length < 1.0e-3) {
            return packed;
        }
        for (int i = 0; i < 3; i++) {
            long rounded = Math.round(axis[i] / length * 127);
            packed |= (int) (rounded & 0xFF) << i * 8;
            axis[i] = rounded;
        }

        // measured from the rounded axis, so what rounding did to it is in the angle
        double roundedLength = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        double flattest = 1;
        for (int i = 0; i < normalCount * 3; i += 3) {
            flattest = Math.min(flattest, (normals[i] * axis[0] + normals[i + 1] * axis[1] + normals[i + 2] * axis[2]) / roundedLength);
        }
        if (flattest <= 0) {
            return NO_CONE << 24;
        }
        double sine = Math.sqrt(Math.max(0, 1 - flattest * flattest));
        // rounded up, except for what is only the error of this calculation
        int roundedSine = Math.min((int) Math.ceil(sine * 127 - 1.0e-4), NO_CONE);
        return packed & 0xFFFFFF | roundedSine << 24;
    }
}
