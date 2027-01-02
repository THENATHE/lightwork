package com.thenathe.lightwork.lighting.dynamic;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.render.LampGrid;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Something that glows and moves, or a heap of such things that lie in one block, as it is drawn here. There is one for
 * everything that glows, however many that are. Those that cast shadows have a {@link DynamicLight} as well, and all
 * others shine in just the same way without it.
 */
public final class Shiner {
    /** How far it can move, in blocks, before the cells it reaches are looked up again. */
    public static final float MARGIN = 1.0F;
    /** How far it can move before the walls around it are, and how far until those say nothing about it any more. */
    private static final double WALL_MARGIN = 0.35;
    private static final double WALL_REACH = 1.0;
    private static final float WALL_SECONDS = 0.25F;
    /** In how many seconds light that goes around corners comes or goes, once the camera loses sight of where it is from. */
    private static final float SIGHT_SECONDS = 0.2F;

    double x;
    double y;
    double z;
    float level;
    BlockLightType.Raytraced.Info info;
    private final int seed;
    /** How many things in a heap it is. */
    int count = 1;
    @Nullable DynamicLight light;
    /** Too fast for anything that is worked out for where it is. */
    boolean isFast;

    private double cellsX = Double.NaN;
    private double cellsY;
    private double cellsZ;
    private float cellsReach;
    private int[] cells = {};
    private int cellChanges;

    private byte @Nullable [] walls;
    private double wallsX;
    private double wallsY;
    private double wallsZ;
    private boolean areWallsOutdated;
    private float wallsShown;

    private float around = 1.0F;
    boolean isInSight = true;

    Shiner(BlockLightType.Raytraced.Info info, int seed) {
        this.info = info;
        this.seed = seed;
    }

    void place(double x, double y, double z, float level) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.level = level;
        float reach = Math.max(info.radius(), Glow.REACH) + MARGIN;

        if (!(squaredFrom(cellsX, cellsY, cellsZ) <= MARGIN * MARGIN) || reach != cellsReach) {
            cellsX = x;
            cellsY = y;
            cellsZ = z;
            cellsReach = reach;
            cells = LampGrid.cellsOf(x, y, z, reach);
            cellChanges++;
        }

        if (walls != null && squaredFrom(wallsX, wallsY, wallsZ) > WALL_REACH * WALL_REACH) {
            walls = null;
            wallsShown = 0.0F;
        }
    }

    private double squaredFrom(double otherX, double otherY, double otherZ) {
        return Vector3d.distanceSquared(x, y, z, otherX, otherY, otherZ);
    }

    /** The cells of a {@link LampGrid} that it reaches, and a number that goes up when those are others. */
    int[] cells() {
        return cells;
    }

    int cellChanges() {
        return cellChanges;
    }

    void fade(float seconds) {
        wallsShown = walls == null ? 0.0F : Math.min(wallsShown + seconds / WALL_SECONDS, 1.0F);
        float step = seconds / SIGHT_SECONDS;
        around += Math.clamp((isInSight ? 1.0F : 0.0F) - around, -step, step);
    }

    boolean needsWalls() {
        return !isFast && shadowStrength() < 1.0F
                && (walls == null || areWallsOutdated || squaredFrom(wallsX, wallsY, wallsZ) > WALL_MARGIN * WALL_MARGIN);
    }

    void measureWalls(LampWalls.Blocks blocks) {
        walls = LampWalls.measure(x, y, z, info.radius(), blocks);
        wallsX = x;
        wallsY = y;
        wallsZ = z;
        areWallsOutdated = false;
    }

    /** Both ends are included. */
    void onChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        float reach = info.radius();
        areWallsOutdated |= x + reach >= minX && x - reach <= maxX + 1 && y + reach >= minY && y - reach <= maxY + 1 && z + reach >= minZ && z - reach <= maxZ + 1;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    /** What the game would have for it at its place, in levels. */
    public float level() {
        return level;
    }

    public float radius() {
        return info.radius();
    }

    public int count() {
        return count;
    }

    /** Its colour in this frame, for all in the heap together. */
    public Vector3f color(LightFrame frame) {
        return RaytracedLight.color(info, frame, count, seed);
    }

    /** The one with shadows, or null if it casts none. */
    public @Nullable DynamicLight light() {
        return light;
    }

    /** How much of its shadows it casts, from 0 to 1. */
    public float shadowStrength() {
        return light == null ? 0.0F : light.strength();
    }

    /** How much of its light is still there where it can only have gone around things. */
    public float around() {
        return light == null ? around : light.goingAround();
    }

    /** For each of 64 directions how far a wall is, as {@code moving_lamps.glsl} reads it. Null if nobody knows. */
    public byte @Nullable [] walls() {
        return walls;
    }

    public float wallsShown() {
        return wallsShown;
    }
}
