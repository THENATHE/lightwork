package com.thenathe.vibrancyvulkanized.rt;

import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;

/**
 * The box of sections around the camera that is complete in the acceleration structure. Rays to the sun are only sent from
 * inside of it, and end at its sides.
 */
record SunCoverage(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    /** How far the scene goes around the section of the camera. One more than {@link #REACH} needs, for when the camera moves on. */
    static final int RADIUS = 5;
    static final int RADIUS_Y = 4;
    /** Blocks from the camera at which maps have taken over. */
    static final float REACH = 64.0F;

    @FunctionalInterface
    interface Built {
        boolean isBuilt(int x, int y, int z);
    }

    /** Grows each side for as long as everything next to it is there. Null if that isn't even the case around the camera. */
    static @Nullable SunCoverage around(SectionPos center, Built built) {
        SunCoverage box = new SunCoverage(center.x(), center.y(), center.z(), center.x(), center.y(), center.z());
        if (!box.isFilled(built)) {
            return null;
        }
        boolean isGrowing = true;
        while (isGrowing) {
            isGrowing = false;
            for (int side = 0; side < 6; side++) {
                SunCoverage layer = box.next(side);
                if (layer.isWithinReach(center) && layer.isFilled(built)) {
                    box = box.with(layer);
                    isGrowing = true;
                }
            }
        }
        return box;
    }

    /** As far as rays are sent at all, for when they only go to mobs and no terrain has to be there first. */
    static SunCoverage withoutTerrain(SectionPos center) {
        return new SunCoverage(center.x() - RADIUS, center.y() - RADIUS_Y, center.z() - RADIUS,
                center.x() + RADIUS, center.y() + RADIUS_Y, center.z() + RADIUS);
    }

    /** All that can cast a shadow up to {@code reach} blocks from the camera, whether it is in the scene yet or not. */
    static SunCoverage everything(SectionPos center, int reach, int minSectionY, int maxSectionY) {
        int radiusX = SunSections.radiusAlongSun(reach);
        int radiusZ = SunSections.radius(reach);
        // the camera can be above or below the world, and still sees the shadows in it
        return new SunCoverage(center.x() - radiusX, Math.min(center.y(), minSectionY) - 1, center.z() - radiusZ,
                center.x() + radiusX, Math.max(center.y(), maxSectionY) + 1, center.z() + radiusZ);
    }

    /**
     * What to give shaders as the reach of rays, where these answer for everything up to {@code reach} blocks to the side of the
     * camera, however far down that is. They start to fade out at three quarters of it.
     */
    float reachWithoutMaps(int reach, double cameraY) {
        double height = Math.max(cameraY - minY * 16, maxY * 16 + 16 - cameraY);
        return (float) Math.hypot(reach, height) / 0.75F + 1.0F;
    }

    /** The layer of sections next to one side, going west, down, north, east, up and south. */
    private SunCoverage next(int side) {
        return switch (side) {
            case 0 -> new SunCoverage(minX - 1, minY, minZ, minX - 1, maxY, maxZ);
            case 1 -> new SunCoverage(minX, minY - 1, minZ, maxX, minY - 1, maxZ);
            case 2 -> new SunCoverage(minX, minY, minZ - 1, maxX, maxY, minZ - 1);
            case 3 -> new SunCoverage(maxX + 1, minY, minZ, maxX + 1, maxY, maxZ);
            case 4 -> new SunCoverage(minX, maxY + 1, minZ, maxX, maxY + 1, maxZ);
            default -> new SunCoverage(minX, minY, maxZ + 1, maxX, maxY, maxZ + 1);
        };
    }

    private SunCoverage with(SunCoverage layer) {
        return new SunCoverage(Math.min(minX, layer.minX), Math.min(minY, layer.minY), Math.min(minZ, layer.minZ),
                Math.max(maxX, layer.maxX), Math.max(maxY, layer.maxY), Math.max(maxZ, layer.maxZ));
    }

    private boolean isWithinReach(SectionPos center) {
        return minX >= center.x() - RADIUS && maxX <= center.x() + RADIUS
                && minY >= center.y() - RADIUS_Y && maxY <= center.y() + RADIUS_Y
                && minZ >= center.z() - RADIUS && maxZ <= center.z() + RADIUS;
    }

    private boolean isFilled(Built built) {
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (!built.isBuilt(x, y, z)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Whether it can't get any larger around this section. */
    boolean isComplete(SectionPos center) {
        return maxX - minX == RADIUS * 2 && maxY - minY == RADIUS_Y * 2 && maxZ - minZ == RADIUS * 2 && isWithinReach(center);
    }
}
