package com.thenathe.vibrancyvulkanized.dynamic;

import com.thenathe.litelights.api.FrameWork;
import com.thenathe.vibrancyvulkanized.render.LampGrid;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * Everything that glows in one frame, and which of it reaches a place. Any thread may ask: nothing in here changes. The
 * grid is that of the frame before as long as the same things glow and none has moved far.
 */
public final class ShownLights {
    static final ShownLights NONE = new ShownLights(new LampGrid(), 0, new Shiner[0], new int[0]);

    /** Counted for all of them together: after a time without any light the next grid must not have the number of an old one. */
    private static int gridsBuilt;

    private final LampGrid grid;
    private final int version;
    /** What the grid was made from: each light, and which cells it had. */
    private final Shiner[] shiners;
    private final int[] cellChanges;

    private final double[] places;
    private final float[] levels;
    private final float[] radii;
    /** What one of them gives without any shadow, as those with shadows are asked for by whoever knows what is in their way. */
    private final boolean[] isUnshadowed;
    private final byte @Nullable [][] walls;
    private final float[] wallsShown;

    private ShownLights(LampGrid grid, int version, Shiner[] shiners, int[] cellChanges) {
        this.grid = grid;
        this.version = version;
        this.shiners = shiners;
        this.cellChanges = cellChanges;
        places = new double[shiners.length * 3];
        levels = new float[shiners.length];
        radii = new float[shiners.length];
        isUnshadowed = new boolean[shiners.length];
        walls = new byte[shiners.length][];
        wallsShown = new float[shiners.length];

        for (int number = 0; number < shiners.length; number++) {
            Shiner shiner = shiners[number];
            places[number * 3] = shiner.x;
            places[number * 3 + 1] = shiner.y;
            places[number * 3 + 2] = shiner.z;
            levels[number] = shiner.level;
            radii[number] = shiner.radius();
            isUnshadowed[number] = shiner.shadowStrength() < 1.0F;
            walls[number] = shiner.walls();
            wallsShown[number] = shiner.wallsShown();
        }
    }

    /** The lights of the next frame. */
    ShownLights with(List<Shiner> next) {
        Shiner[] all = next.toArray(Shiner[]::new);

        if (isGridOf(all)) {
            return new ShownLights(grid, version, all, cellChanges);
        }

        LampGrid sorted = new LampGrid();
        int[] changes = new int[all.length];

        for (int number = 0; number < all.length; number++) {
            changes[number] = all[number].cellChanges();
        }

        sorted.build(next.stream().map(Shiner::cells).toList());
        FrameWork.count(FrameWork.Kind.MOVING_GRIDS_BUILT, 1);
        FrameWork.count(FrameWork.Kind.MOVING_GRID_ENTRIES, sorted.getListsLength());
        return new ShownLights(sorted, ++gridsBuilt, all, changes);
    }

    private boolean isGridOf(Shiner[] all) {
        if (all.length != shiners.length) {
            return false;
        }

        for (int number = 0; number < all.length; number++) {
            if (all[number] != shiners[number] || all[number].cellChanges() != cellChanges[number]) {
                return false;
            }
        }

        return true;
    }

    public LampGrid grid() {
        return grid;
    }

    /** Another number for every other grid. */
    public int version() {
        return version;
    }

    /** Whether a box is within the radius of any of them that shines without all of its shadow. */
    public boolean reachesUnshadowed(AABB box) {
        Vec3 middle = box.getCenter();
        int start = grid.findList(middle.x, middle.y, middle.z);

        if (start == 0) {
            return false;
        }

        int[] lists = grid.getLists();

        for (int place = start + 1; place <= start + lists[start]; place++) {
            int number = lists[place];

            if (isUnshadowed[number]
                    && box.distanceToSqr(new Vec3(places[number * 3], places[number * 3 + 1], places[number * 3 + 2])) < radii[number] * radii[number]) {
                return true;
            }
        }

        return false;
    }

    /** The brightest of them at a place, in levels of light. */
    float levelAt(double x, double y, double z) {
        return levelAt(x, y, z, false);
    }

    float unshadowedLevelAt(double x, double y, double z) {
        return levelAt(x, y, z, true);
    }

    private float levelAt(double x, double y, double z, boolean onlyUnshadowed) {
        int start = grid.findList(x, y, z);

        if (start == 0) {
            return 0.0F;
        }

        int[] lists = grid.getLists();
        float brightest = 0.0F;

        for (int place = start + 1; place <= start + lists[start]; place++) {
            int number = lists[place];

            if (onlyUnshadowed && !isUnshadowed[number]) {
                continue;
            }

            double distance = Vector3d.distance(places[number * 3], places[number * 3 + 1], places[number * 3 + 2], x, y, z);
            float level = levels[number] - (float) distance * Glow.FALLOFF;

            if (level > brightest) {
                brightest = Math.max(brightest, level * passed(number, x, y, z, (float) distance));
            }
        }

        return brightest;
    }

    /** What walls leave of a light, as in {@code moving_lamps.glsl}. */
    private float passed(int number, double x, double y, double z, float distance) {
        byte[] around = walls[number];

        if (around == null || distance < 1.0F) {
            return 1.0F;
        }

        double toX = x - places[number * 3];
        double toY = y - places[number * 3 + 1];
        double toZ = z - places[number * 3 + 2];
        return LampWalls.passed(LampWalls.distanceTowards(around, toX, toY, toZ), distance, wallsShown[number]);
    }
}
