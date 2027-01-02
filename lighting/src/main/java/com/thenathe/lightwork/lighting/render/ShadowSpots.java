package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.lighting.resources.ShadowCasters.Caster;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Where the shadows of blocks that glow come from. A shadow ray needs a point to go to, and the light of glowstone comes from
 * all of its sides:
 *
 * <ul>
 * <li>One that stands free has it in its middle. Rays end where they enter the light's own block, so it is not in its own way.
 * That goes for candles and other small ones too: as low as those are, the floor around them would count as turned away.
 * <li>One that is set into a floor, a wall or a ceiling has it just outside of the side that is free. From its middle the
 * surface around it would count as turned away from the light, and the blocks beside it would be in the way.
 * <li>One in a wall with both sides free has two.
 * <li>One with blocks on all sides has none.
 * </ul>
 *
 * Lights of the same kind that touch share one point for each patch of up to {@link #TILE} blocks to a side, so that a ceiling
 * of a hundred of them is not a hundred lamps. {@link LampPatches} has the same for lamps.
 */
public final class ShadowSpots {
    /** Has to divide a section, as every section is worked out by itself. */
    static final int TILE = 4;
    /** How far from its middle the light of a block is that is only seen from one side. That is in the block in front of it. */
    static final double OUTSIDE = 0.95;

    /** Shadows start about a block away from a light, and one of less than this has nothing left there for them to take. */
    public static final float LEAST_LEVEL = 2.0F;

    // west, east, down, up, north, south: the two of an axis beside each other
    static final int[][] SIDES = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
    static final Shift NONE = new Shift(0, 0, 0);

    private ShadowSpots() {
    }

    /** What is around the lights, by coordinates in the world. */
    @FunctionalInterface
    public interface Surroundings {
        /** Whether a block fills all of its place and lets no light through, as other lights do. */
        boolean isClosed(int x, int y, int z);
    }

    public record Glowing(BlockPos pos, BlockState state, Caster caster) {
    }

    /** {@code block} is one of those whose light it is, and {@code level} what the game's light would have there. */
    public record Spot(BlockPos block, BlockState state, double x, double y, double z, float level) {
    }

    /** To which sides of its block a light is moved. */
    record Shift(int x, int y, int z) {
        int axes() {
            return Math.abs(x) + Math.abs(y) + Math.abs(z);
        }

        int along(BlockPos pos) {
            return pos.getX() * x + pos.getY() * y + pos.getZ() * z;
        }
    }

    record Patch(Block block, Shift shift, int tileX, int tileY, int tileZ) {
    }

    /** All lights of a section, in the order they are given in. */
    public static List<Spot> find(List<Glowing> lights, Surroundings surroundings) {
        List<Spot> spots = new ArrayList<>();
        Map<Patch, List<Glowing>> patches = new LinkedHashMap<>();

        for (Glowing light : lights) {
            if (!light.caster.isFullBlock()) {
                add(patches, light, NONE);
                continue;
            }

            for (Shift shift : shiftsOf(light.pos, surroundings)) {
                if (shift.equals(NONE)) {
                    // all around it is lit from its middle, which would be wrong for one that isn't there
                    spots.add(spotOf(List.of(light), shift));
                } else {
                    add(patches, light, shift);
                }
            }
        }

        patches.forEach((patch, inPatch) -> {
            while (!inPatch.isEmpty()) {
                spots.add(spotOf(takeTouching(inPatch), patch.shift));
            }
        });
        spots.removeIf(spot -> spot.level < LEAST_LEVEL);
        return spots;
    }

    static void add(Map<Patch, List<Glowing>> patches, Glowing light, Shift shift) {
        add(patches, light, shift, TILE);
    }

    static void add(Map<Patch, List<Glowing>> patches, Glowing light, Shift shift, int tile) {
        Patch patch = new Patch(light.state.getBlock(), shift, Math.floorDiv(light.pos.getX(), tile), Math.floorDiv(light.pos.getY(), tile),
                Math.floorDiv(light.pos.getZ(), tile));
        patches.computeIfAbsent(patch, unknown -> new ArrayList<>()).add(light);
    }

    /** Where a full block has its lights, which is nowhere if no side of it is free. */
    static List<Shift> shiftsOf(BlockPos pos, Surroundings surroundings) {
        boolean[] isFree = new boolean[SIDES.length];
        boolean isAnyFree = false;

        for (int side = 0; side < SIDES.length; side++) {
            isFree[side] = !isClosed(surroundings, pos, SIDES[side]);
            isAnyFree |= isFree[side];
        }

        if (!isAnyFree) {
            return List.of();
        }

        int[] towards = new int[3];
        int openAxis = -1;

        for (int axis = 0; axis < 3; axis++) {
            boolean isSetInBefore = isFree[axis * 2] && isSetIn(pos, axis * 2, isFree, surroundings);
            boolean isSetInAfter = isFree[axis * 2 + 1] && isSetIn(pos, axis * 2 + 1, isFree, surroundings);

            if (isSetInBefore && isSetInAfter) {
                if (openAxis >= 0) {
                    // a post or a beam, which is best lit around from its middle
                    return List.of(NONE);
                }

                openAxis = axis;
            } else {
                towards[axis] = isSetInBefore ? -1 : isSetInAfter ? 1 : 0;
            }
        }

        List<Shift> shifts = new ArrayList<>();

        for (int end = -1; end <= 1; end += 2) {
            if (openAxis >= 0) {
                towards[openAxis] = end;
            }

            Shift shift = new Shift(towards[0], towards[1], towards[2]);

            if (shift.axes() > 1 && surroundings.isClosed(pos.getX() + shift.x, pos.getY() + shift.y, pos.getZ() + shift.z)) {
                shift = towardsOne(shift, openAxis);
            }

            if (!shifts.contains(shift)) {
                shifts.add(shift);
            }
        }

        return shifts;
    }

    /** For where the corner it would be moved to has a block: to a single side, whose block is free. */
    private static Shift towardsOne(Shift shift, int preferredAxis) {
        if (preferredAxis == 0 || preferredAxis < 0 && shift.x != 0) {
            return new Shift(shift.x, 0, 0);
        }

        return preferredAxis == 1 || preferredAxis < 0 && shift.y != 0 ? new Shift(0, shift.y, 0) : new Shift(0, 0, shift.z);
    }

    /** Whether a block beside it goes on in the same plane as one of its free sides, so that the light has to be in front of both. */
    private static boolean isSetIn(BlockPos pos, int freeSide, boolean[] isFree, Surroundings surroundings) {
        for (int side = 0; side < SIDES.length; side++) {
            if (side / 2 != freeSide / 2 && !isFree[side]) {
                int[] beside = {SIDES[side][0] + SIDES[freeSide][0], SIDES[side][1] + SIDES[freeSide][1], SIDES[side][2] + SIDES[freeSide][2]};

                if (!isClosed(surroundings, pos, beside)) {
                    return true;
                }
            }
        }

        return false;
    }

    static boolean isClosed(Surroundings surroundings, BlockPos pos, int[] offset) {
        return surroundings.isClosed(pos.getX() + offset[0], pos.getY() + offset[1], pos.getZ() + offset[2]);
    }

    /** Takes the first out of a list and all that touch it, corners included, or touch one that does. */
    static List<Glowing> takeTouching(List<Glowing> lights) {
        List<Glowing> taken = new ArrayList<>();
        taken.add(lights.removeFirst());

        for (int index = 0; index < taken.size(); index++) {
            BlockPos pos = taken.get(index).pos;
            lights.removeIf(other -> {
                boolean isTouching = other.pos.distChessboard(pos) <= 1;

                if (isTouching) {
                    taken.add(other);
                }

                return isTouching;
            });
        }

        return taken;
    }

    static Spot spotOf(List<Glowing> lights, Shift shift) {
        // in front of all of them
        int outermost = lights.stream().mapToInt(light -> shift.along(light.pos)).max().orElseThrow();
        List<Glowing> inFront = lights.stream().filter(light -> shift.along(light.pos) == outermost).toList();

        double middleX = inFront.stream().mapToInt(light -> light.pos.getX()).average().orElseThrow();
        double middleY = inFront.stream().mapToInt(light -> light.pos.getY()).average().orElseThrow();
        double middleZ = inFront.stream().mapToInt(light -> light.pos.getZ()).average().orElseThrow();
        Glowing nearest = null;
        double nearestDistance = Double.MAX_VALUE;

        for (Glowing light : inFront) {
            double distance = away(light.pos, middleX, middleY, middleZ);

            if (distance < nearestDistance) {
                nearest = light;
                nearestDistance = distance;
            }
        }

        BlockPos atMiddle = BlockPos.containing(middleX + 0.5, middleY + 0.5, middleZ + 0.5);

        if (inFront.stream().noneMatch(light -> light.pos.equals(atMiddle))) {
            // around a hole or a corner, where nothing says what is in the middle
            middleX = nearest.pos.getX();
            middleY = nearest.pos.getY();
            middleZ = nearest.pos.getZ();
        }

        double farthest = 0.0;
        int level = 0;

        for (Glowing light : lights) {
            farthest = Math.max(farthest, away(light.pos, middleX, middleY, middleZ));
            level = Math.max(level, light.caster.level());
        }

        // The game counts from each block of the patch by itself, so beside its edge there is more light than one point in the
        // middle would give. Half of the way there is as close as one number gets.
        return new Spot(
                nearest.pos,
                nearest.state,
                middleX + 0.5 + shift.x * OUTSIDE,
                middleY + 0.5 + shift.y * OUTSIDE,
                middleZ + 0.5 + shift.z * OUTSIDE,
                level - shift.axes() + (float) farthest / 2.0F);
    }

    /** As the game's light counts it. */
    private static double away(BlockPos pos, double x, double y, double z) {
        return Math.abs(pos.getX() - x) + Math.abs(pos.getY() - y) + Math.abs(pos.getZ() - z);
    }
}
