package com.thenathe.litelights.render.feature.particles;

import com.thenathe.litelights.render.PackResolution;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

/**
 * The size of particles' pixels. A particle flies between blocks of every kind, so its pixels are as
 * large as a texel of the pack's blocks (a sixteenth of a block at vanilla's resolution), and it is a
 * whole number of them across: a snowflake a sixth of a block wide is three pixels at 16, five at 32.
 * Its picture is made for each of those numbers when the packs load ({@link SizedSprites}).
 *
 * <p>Where the pack's texels would be too fine a particle's pixels are 2, 3 or more of them wide, the
 * same for every particle of its kind: past {@link #FINEST} to a block, past {@link #MOST_ACROSS}
 * across the kind's largest (smoke), and for streaks, which are one pixel wide.
 *
 * <p>What lies on the water or slides down a wall also has its place on the texels of what it lies on.
 */
public final class ParticleGrid {
    /** Pixels to a block at most, and pixels across a particle at most: more can't be seen and only fill the atlas. */
    private static final int FINEST = 64;
    public static final int MOST_ACROSS = 40;
    /** A streak's lengths go up to this many blocks, in this many steps. */
    private static final float LONGEST_STREAK = 1.5f;
    static final int STREAK_LENGTHS = 12;

    private static volatile ParticleGrid current = new ParticleGrid(PackResolution.VANILLA, PackResolution.VANILLA);

    private final int packTexels;
    private final int waterTexels;
    /** By kind: a pixel's size in blocks, the most pixels across, and the pixels between two of a streak's lengths. */
    private final float[] pixel = new float[ParticleKind.all().size()];
    private final int[] mostAcross = new int[ParticleKind.all().size()];
    private final int[] lengthStep = new int[ParticleKind.all().size()];
    /** By a group's kind, its picture's number and the layout. */
    private final DropGroupLayout[][][] layouts = new DropGroupLayout[ParticleKind.all().size()][][];

    ParticleGrid(int packTexels, int waterTexels) {
        this.packTexels = packTexels;
        this.waterTexels = waterTexels;
        for (ParticleKind kind : ParticleKind.all()) {
            ParticleKind single = kind.member == null ? kind : kind.member;
            if (single.shape == ParticleKind.Shape.STREAK) {
                int texels = texels(single);
                int wide = Math.max(Math.ceilDiv(texels, FINEST), Math.round(2.0f * single.largest * texels));
                pixel[kind.id] = Math.max(1, wide) / (float) texels;
                mostAcross[kind.id] = 1;
                lengthStep[kind.id] = Math.max(1, Math.ceilDiv(Math.round(LONGEST_STREAK / pixel[kind.id]), STREAK_LENGTHS));
            } else {
                pixel[kind.id] = pixelSize(texels(single), single.largest);
                mostAcross[kind.id] = Math.max(1, Math.round(2.0f * single.largest / pixel[kind.id]));
            }
            if (kind.groupSize > 1) {
                layouts[kind.id] = layouts(kind);
            }
        }
    }

    private DropGroupLayout[][] layouts(ParticleKind kind) {
        DropGroupLayout[][] sized = new DropGroupLayout[pictures(kind)][DropGroupLayout.VARIANTS];
        for (int picture = 0; picture < sized.length; picture++) {
            for (int variant = 0; variant < DropGroupLayout.VARIANTS; variant++) {
                sized[picture][variant] = kind.layout(variant).sized(pictureWidth(kind, picture), pictureHeight(kind, picture));
            }
        }
        return sized;
    }

    /** The grid of these packs. Any thread. */
    static ParticleGrid read(ResourceManager resources) {
        return new ParticleGrid(PackResolution.mostBlocks(resources), PackResolution.stillWater(resources));
    }

    public static ParticleGrid current() {
        return current;
    }

    static void use(ParticleGrid grid) {
        current = grid;
    }

    /** Texels to a block of the water's top. */
    public int waterTexels() {
        return waterTexels;
    }

    public int packTexels() {
        return packTexels;
    }

    /** The side of a pixel, in blocks, on something with this many texels to a block, for a particle whose half size reaches {@code largest}. */
    public static float pixelSize(int texels, float largest) {
        int wide = Math.max(Math.ceilDiv(texels, FINEST), Mth.ceil(2.0f * largest * texels / MOST_ACROSS));
        return Math.max(1, wide) / (float) texels;
    }

    /** How many pixels a particle of this half size is across. */
    public static int across(float halfSize, float pixel) {
        return Math.clamp(Math.round(2.0f * halfSize / pixel), 1, MOST_ACROSS);
    }

    /** The middle of a span whose low end is moved to the nearest texel's edge; world coordinates. */
    public static double onTexels(double middle, double halfSize, int texels) {
        return Math.floor((middle - halfSize) * texels + 0.5) / texels + halfSize;
    }

    int texels(ParticleKind kind) {
        return kind.onWater ? waterTexels : packTexels;
    }

    float pixel(ParticleKind kind) {
        return pixel[kind.id];
    }

    /** How many pictures each of a kind's sprites has: one for each size, or for each length of a streak. */
    int pictures(ParticleKind kind) {
        return lengthStep[kind.id] > 0 ? STREAK_LENGTHS : mostAcross[kind.id];
    }

    /** The picture of a particle this large (its half size, or half length for a streak). */
    int picture(ParticleKind kind, float half) {
        int pixelsPerPicture = Math.max(1, lengthStep[kind.id]);
        return Math.clamp(Math.round(2.0f * half / (pixel[kind.id] * pixelsPerPicture)), 1, pictures(kind)) - 1;
    }

    /** In pixels; for a group, of one of its members. */
    int pictureWidth(ParticleKind kind, int picture) {
        return lengthStep[kind.id] > 0 ? 1 : picture + 1;
    }

    int pictureHeight(ParticleKind kind, int picture) {
        return Math.max(1, lengthStep[kind.id]) * (picture + 1);
    }

    float halfWidth(ParticleKind kind, int picture) {
        return pictureWidth(kind, picture) * pixel[kind.id] * 0.5f;
    }

    float halfHeight(ParticleKind kind, int picture) {
        return pictureHeight(kind, picture) * pixel[kind.id] * 0.5f;
    }

    /** How the group with this seed lies on its quad, in pixels. */
    DropGroupLayout layout(ParticleKind kind, int seed, int picture) {
        return layouts[kind.id][picture][Math.floorMod(seed, DropGroupLayout.VARIANTS)];
    }
}
