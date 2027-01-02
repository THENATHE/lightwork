package com.thenathe.lightwork.api;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Grid rays as other modules see them: whether core's copy of the world's blocks answers for shadows in this frame, and what
 * has a box in it beside the blocks. While it does, nobody draws a shadow map, and every light's shader asks
 * {@code lightwork_grid_light} in {@code lightwork:grid_rays.glsl}.
 */
public final class GridRays {
    private static volatile boolean inUse;
    private static volatile boolean wantedByLamps;
    private static final Set<EntityType<?>> BOXED = ConcurrentHashMap.newKeySet();
    /**
     * Blocks that cast no shadow from any light, whoever sends the ray. Glow lichen is a thin glowing skin on a wall:
     * with a shape it kept the sun and the lamps from the wall under it and from whatever lay behind.
     */
    private static final Set<Block> CAST_NOTHING = Set.of(Blocks.GLOW_LICHEN);
    private static volatile ClearRooms clearRooms = (blockX, blockY, blockZ) -> 0;
    private static volatile MoversAround moversAround = (x, y, z, drawnPastBoxes) -> new Movers(-1L, 0.0f);
    private static volatile Refresh refresh = Refresh.EVERY_FRAME;
    private static volatile TorchShadows torchShadows = TorchShadows.PLAIN;
    private static volatile long movedMobs = -1L;

    /** What core knows of the room around a lamp. */
    @FunctionalInterface
    public interface ClearRooms {
        int around(int blockX, int blockY, int blockZ);
    }

    /**
     * What core knows of the mobs around a lamp: a bit for each part of the directions around it that a mob is in,
     * as {@code lightwork_grid_lamp_faces_movers} in grid_rays.glsl reads them, and how far the nearest mob is in blocks.
     */
    public record Movers(long directions, float nearest) {
    }

    @FunctionalInterface
    public interface MoversAround {
        Movers seenFrom(double x, double y, double z, boolean drawnPastBoxes);
    }

    /**
     * Shadow refresh for whoever keeps the answers of lamps' rays over frames, as core keeps the sun's. The screen is
     * in squares of {@link #SQUARE} pixels, and the square at (x, y) sends new rays in a frame where
     * {@code (x + 2 * y) % framesForAll == turn}. A ray that passes within {@code changedReach} blocks of the place
     * {@code changedX}, {@code changedY}, {@code changedZ}, relative to the corner of the camera's block, is sent
     * again whatever its square: a block changed there. Below 0 where none has.
     */
    public record Refresh(int turn, int framesForAll, float changedX, float changedY, float changedZ, float changedReach) {
        /** Pixels along the side of a square. */
        public static final int SQUARE = 16;
        static final Refresh EVERY_FRAME = new Refresh(0, 1, 0.0F, 0.0F, 0.0F, -1.0F);
    }

    /**
     * What the player chose for the lamps' shadow rays, for whoever sends them: "Torch shadow resolution" in Shadows
     * and the three rows at the foot of "Torches and lamps · more".
     *
     * @param halvings    how many times the pass's picture is halved along each side: 0 for a ray a pixel, 1 for
     *                    Half, 2 for Quarter
     * @param slowerTurns with Shadow refresh, a square's turn comes half as often for lamps as for the sun
     * @param strongest   only this many lamps send a ray at a pixel, the strongest there, and the others count as
     *                    shining on it; 0 for all of them ("Torch shadow culling")
     * @param sparesRays  "Misc torch optimizations": no ray for a lamp whose light on a surface is too faint to be
     *                    drawn and whose shadow takes nothing from the game's own light there, and with Shadow
     *                    refresh plants keep their answers between their turns like flat sides do
     * @param softStep    how many pixels of the screen to each side the answers lie that a soft edge is made from, or 0 for
     *                    hard edges ("Soften torch shadow edges" and "Shadow blur reach")
     * @param sharedWithin lamps in the same cube of this many blocks a side send one ray for all of them to ground that
     *                    is further than that from them; 1 for a ray each ("Share torch shadows")
     * @param coarseLight the light on blocks is worked out once for two by two pixels ("Torch light resolution")
     * @param mobsRead    mobs are lit with what the rays for the screen found and send none of their own ("Mobs share torch rays")
     * @param hardwareRaysToo in Ray Traced the lamps' hardware rays are sent for the screen as well, so that all of the above holds
     *                    for them, and not by whatever is drawn ("Faster torch rays")
     */
    public record TorchShadows(int halvings, boolean slowerTurns, int strongest, boolean sparesRays, int softStep, int sharedWithin, boolean coarseLight,
                               boolean mobsRead, boolean hardwareRaysToo) {
        /** {@link #softStep} at a Shadow blur reach of 100%. */
        public static final int USUAL_SOFT_STEP = 4;
        /** Every ray of every lamp in every pixel. */
        public static final TorchShadows PLAIN = new TorchShadows(0, false, 0, false, 0, 1, false, false, false);

        public boolean softEdges() {
            return softStep > 0;
        }
    }

    private GridRays() {
    }

    /** As of the frame core last set up. */
    public static TorchShadows torchShadows() {
        return torchShadows;
    }

    /** From core, once a frame. */
    public static void setTorchShadows(TorchShadows inThisFrame) {
        torchShadows = inThisFrame;
    }

    /** As of the frame core last set up. */
    public static Refresh refresh() {
        return refresh;
    }

    /**
     * A bit for each group of the mobs' boxes in the grid that has one in it that moved within the last frames. An
     * answer that was kept for a ray past none of these is still right, whatever other mobs the ray passes.
     */
    public static long movedMobs() {
        return movedMobs;
    }

    /** From core, once a frame. */
    public static void setMovedMobs(long groups) {
        movedMobs = groups;
    }

    /** From core, once a frame. */
    public static void setRefresh(Refresh inThisFrame) {
        refresh = inThisFrame;
    }

    /** As of the frame core last set up. */
    public static boolean inUse() {
        return inUse;
    }

    /**
     * Whether entities of a type cast a shadow as a box. All others keep the round shadow of the game, items on the ground
     * among them.
     */
    public static boolean boxes(EntityType<?> type) {
        return BOXED.contains(type);
    }

    /** Whether a block is left out of everything a shadow ray can meet: the block grid, and the scene of hardware rays. */
    public static boolean castsNothing(BlockState state) {
        return CAST_NOTHING.contains(state.getBlock());
    }

    /** Whether a module has lamps whose shadows are to come from the grid, also where there is no sun or moon. */
    public static boolean wantedByLamps() {
        return wantedByLamps;
    }

    public static void setWantedByLamps(boolean wanted) {
        wantedByLamps = wanted;
    }

    /**
     * The room around a lamp that has nothing in it that casts a shadow, for the lamp's shader to send no ray from
     * within it: how many blocks it goes on past the block the lamp's light comes from, four bits each towards less
     * and more x, then y, then z ({@code lightwork_grid_lamp_is_clear} in grid_rays.glsl). 0 while nothing is known of the
     * lamp or no rays are to be skipped. On the render thread, for a lamp that stays where it is.
     */
    public static int clearAround(int blockX, int blockY, int blockZ) {
        return clearRooms.around(blockX, blockY, blockZ);
    }

    /** From core, once. */
    public static void setClearRooms(ClearRooms rooms) {
        clearRooms = rooms;
    }

    /**
     * Which ways from a lamp at a place in the world a mob is that can shade its light, in this frame. All bits
     * where nothing is known, none where no mob is within the lamp's reach or mobs cast no shadow from lamps. On the
     * render thread, after the frame's grid is set. {@code drawnPastBoxes} is for a lamp whose rays go on to a mob's
     * real shape wherever they come near its box (hardware rays): a mob then counts for as far as it is drawn.
     */
    public static Movers moversSeenFrom(double x, double y, double z, boolean drawnPastBoxes) {
        return moversAround.seenFrom(x, y, z, drawnPastBoxes);
    }

    /** From core, once. */
    public static void setMoversAround(MoversAround movers) {
        moversAround = movers;
    }

    /** From core, once a frame. */
    public static void setInUse(boolean inUse) {
        GridRays.inUse = inUse;
    }

    /** From core, when it first gives an entity of a type a box. */
    public static void addBoxed(EntityType<?> type) {
        BOXED.add(type);
    }
}
