package com.thenathe.layeredclouds;

import java.util.Arrays;

/**
 * How much of its fair-weather cloud each place keeps, for a caller that wants fewer clouds over dry land or at night
 * (since 1.8.0): 1 leaves the sky as the settings ask for it, 0.5 has about half the clouds (which cover rather more than
 * half of what they did, as clouds overlap), over 1 more of them. It works as the clear patches do: a level's flat clouds
 * thin by the share, and bodies are kept or dropped whole by their own hash, so a lower share keeps a part of what a
 * higher one does and no cloud changes shape. Storms take no notice.
 *
 * <p>A cover is an amount for the whole sky times a map of amounts, one at each corner of a grid of squares in cloud
 * space, smoothly blended between them; outside the map its nearest edge goes on. The map belongs to the land while the
 * clouds drift over it, so a caller moves its corner as they drift, in steps: each step samples the chunks where the
 * amounts differ from place to place again, and what changed fades. Chunks where every amount near them is the same,
 * before and after, are left alone.
 *
 * <p>Amounts are rounded to {@link #STEPS} steps, so ones that creep don't sample the sky again at every build.
 *
 * @since 1.8.0
 */
public final class CloudCover {
    /** The sky as the settings ask for it. */
    public static final CloudCover ALL = new CloudCover(0.0, 0.0, 1.0, 1, new float[] {1.0f});
    /** The most cloud a place can have, against what the settings ask for. */
    public static final float MOST = 2.0f;
    private static final float STEPS = 32.0f;

    private final double cornerX;
    private final double cornerZ;
    private final double square;
    private final int across;
    private final float[] amounts;

    private CloudCover(double cornerX, double cornerZ, double square, int across, float[] amounts) {
        this.cornerX = cornerX;
        this.cornerZ = cornerZ;
        this.square = square;
        this.across = across;
        this.amounts = amounts;
    }

    /** The same amount everywhere. */
    public static CloudCover everywhere(float amount) {
        float rounded = rounded(amount);
        return rounded == 1.0f ? ALL : new CloudCover(0.0, 0.0, 1.0, 1, new float[] {rounded});
    }

    /**
     * A map of amounts.
     *
     * @param sky     the whole sky's amount, which every amount of the map is multiplied by
     * @param cornerX where the map's first amount lies, in cloud space
     * @param square  how far apart the amounts are, in blocks
     * @param across  how many amounts there are along each side
     * @param amounts the amounts, row by row along x
     */
    public static CloudCover of(float sky, double cornerX, double cornerZ, double square, int across, float[] amounts) {
        if (across < 1 || amounts.length != across * across || !(square > 0.0)) {
            throw new IllegalArgumentException("A map of " + across + " by " + across + " amounts " + square + " blocks apart, given "
                + amounts.length);
        }
        float[] rounded = new float[amounts.length];
        boolean even = true;
        for (int index = 0; index < amounts.length; index++) {
            rounded[index] = rounded(sky * amounts[index]);
            even &= rounded[index] == rounded[0];
        }
        return even ? everywhere(rounded[0]) : new CloudCover(cornerX, cornerZ, square, across, rounded);
    }

    private static float rounded(float amount) {
        return Float.isNaN(amount) ? 1.0f : Math.round(Math.clamp(amount, 0.0f, MOST) * STEPS) / STEPS;
    }

    /** The share of its fair-weather cloud a point of cloud space keeps. */
    public double keep(double x, double z) {
        if (across == 1) {
            return amounts[0];
        }
        double column = Math.clamp((x - cornerX) / square, 0.0, across - 1.0);
        double row = Math.clamp((z - cornerZ) / square, 0.0, across - 1.0);
        int firstColumn = Math.min((int) column, across - 2);
        int firstRow = Math.min((int) row, across - 2);
        double alongX = smooth(column - firstColumn);
        double alongZ = smooth(row - firstRow);
        int first = firstColumn + firstRow * across;
        double near = amounts[first] + (amounts[first + 1] - amounts[first]) * alongX;
        double far = amounts[first + across] + (amounts[first + across + 1] - amounts[first + across]) * alongX;
        return near + (far - near) * alongZ;
    }

    private static double smooth(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    /** Whether every point of a rectangle of cloud space surely keeps the same share under both covers. */
    boolean sameOver(CloudCover other, double minX, double minZ, double maxX, double maxZ) {
        if (this == other) {
            return true;
        }
        float even = evenOver(minX, minZ, maxX, maxZ);
        if (!Float.isNaN(even)) {
            return even == other.evenOver(minX, minZ, maxX, maxZ);
        }
        return cornerX == other.cornerX && cornerZ == other.cornerZ && square == other.square && across == other.across
            && Arrays.equals(amounts, other.amounts);
    }

    /** The one amount a rectangle has everywhere, or NaN where it varies. */
    private float evenOver(double minX, double minZ, double maxX, double maxZ) {
        int firstColumn = nodeBefore(minX - cornerX);
        int lastColumn = nodeAfter(maxX - cornerX);
        int firstRow = nodeBefore(minZ - cornerZ);
        int lastRow = nodeAfter(maxZ - cornerZ);
        float even = amounts[firstColumn + firstRow * across];
        for (int row = firstRow; row <= lastRow; row++) {
            for (int column = firstColumn; column <= lastColumn; column++) {
                if (amounts[column + row * across] != even) {
                    return Float.NaN;
                }
            }
        }
        return even;
    }

    private int nodeBefore(double blocks) {
        return (int) Math.clamp(Math.floor(blocks / square), 0.0, across - 1.0);
    }

    private int nodeAfter(double blocks) {
        return (int) Math.clamp(Math.ceil(blocks / square), 0.0, across - 1.0);
    }
}
