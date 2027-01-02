package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.lighting.render.ShadowSpots.Glowing;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Patch;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Shift;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Spot;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Surroundings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Lamps that fill their block and touch each other, such as a ceiling of redstone lamps. They ask one ray for all lamps of a
 * patch, which goes to where {@link ShadowSpots} has the shadows of glowstone come from. Each still shines by itself, from
 * its own middle: what the lamps and blocks right beside it keep of its light is known without a ray, by the side it leaves
 * the lamp on.
 */
public final class LampPatches {
    /** Two beside each other are as well off with a ray each. */
    private static final int LEAST_LAMPS = 3;
    /** Those of less, such as furnaces, have few places in common, and little to gain. */
    private static final float LEAST_REACH = 8.0F;
    private static final double OFF_MIDDLE = 0.01;
    /** One bit for each side of a block. */
    static final int ALL_SIDES = 63;

    private LampPatches() {
    }

    /**
     * Where the ray of a lamp goes. {@code closedSides} are those that its light can't leave it on, in the order of
     * {@link ShadowSpots#SIDES}. It has none to go to if that is all of them. In a wall with both sides free the light that goes
     * up {@code axis}, 0 to 2, has another one than the light that goes down, and otherwise {@code axis} is -1.
     */
    public record Sharing(int closedSides, @Nullable Spot spot, @Nullable Spot upwards, int axis) {
    }

    /** The lamps that aren't in {@code lamps} are by themselves. The level of a spot is how far it has to reach. */
    public record Found(Map<BlockPos, Sharing> lamps, Set<Spot> spots) {
    }

    /** Whether a lamp can share its shadows, which takes one that nothing shines through and that shines from its middle. */
    public static boolean canShare(BlockState state, double x, double y, double z, float radius) {
        return radius >= LEAST_REACH && state.isSolidRender()
                && new Vec3(x, y, z).closerThan(new Vec3(0.5, 0.5, 0.5), OFF_MIDDLE);
    }

    /** All lamps of a section. The level of each is how far it shines, in blocks. */
    public static Found find(List<Glowing> lamps, Surroundings surroundings) {
        Map<Patch, List<Glowing>> patches = new LinkedHashMap<>();
        Map<BlockPos, List<Shift>> shifts = new LinkedHashMap<>();

        for (Glowing lamp : lamps) {
            List<Shift> ofLamp = ShadowSpots.shiftsOf(lamp.pos(), surroundings);

            if (!ofLamp.contains(ShadowSpots.NONE)) {
                shifts.put(lamp.pos(), ofLamp);
                ofLamp.forEach(shift -> ShadowSpots.add(patches, lamp, shift));
            }
        }

        Map<BlockPos, Map<Shift, Spot>> spotsOfLamps = new LinkedHashMap<>();

        patches.forEach((patch, inPatch) -> {
            while (!inPatch.isEmpty()) {
                List<Glowing> touching = ShadowSpots.takeTouching(inPatch);

                if (touching.size() >= LEAST_LAMPS) {
                    Spot spot = reachingAll(ShadowSpots.spotOf(touching, patch.shift()), touching);
                    touching.forEach(lamp -> spotsOfLamps.computeIfAbsent(lamp.pos(), unknown -> new LinkedHashMap<>()).put(patch.shift(), spot));
                }
            }
        });

        Map<BlockPos, Sharing> sharing = new LinkedHashMap<>();
        Set<Spot> spots = new LinkedHashSet<>();

        shifts.forEach((pos, ofLamp) -> {
            List<Spot> found = new ArrayList<>(spotsOfLamps.getOrDefault(pos, Map.of()).values());

            // one that would still need a ray of its own on one side sends it for both
            if (found.size() == ofLamp.size()) {
                spots.addAll(found);
                sharing.put(pos, sharingOf(pos, ofLamp, spotsOfLamps.getOrDefault(pos, Map.of()), surroundings));
            }
        });

        return new Found(sharing, spots);
    }

    /** As far as the light of any of the lamps gets, or a place that one of them shines on would have no answer. */
    private static Spot reachingAll(Spot spot, List<Glowing> lamps) {
        double reach = 0.0;

        for (Glowing lamp : lamps) {
            reach = Math.max(reach, lamp.caster().level() + Vec3.atCenterOf(lamp.pos()).distanceTo(new Vec3(spot.x(), spot.y(), spot.z())));
        }

        return new Spot(spot.block(), spot.state(), spot.x(), spot.y(), spot.z(), (float) reach);
    }

    private static Sharing sharingOf(BlockPos pos, List<Shift> shifts, Map<Shift, Spot> spots, Surroundings surroundings) {
        int closedSides = 0;

        for (int side = 0; side < ShadowSpots.SIDES.length; side++) {
            closedSides |= ShadowSpots.isClosed(surroundings, pos, ShadowSpots.SIDES[side]) ? 1 << side : 0;
        }

        if (shifts.isEmpty()) {
            return new Sharing(ALL_SIDES, null, null, -1);
        }

        Shift first = shifts.getFirst();
        Shift last = shifts.getLast();
        int axis = first.x() * last.x() < 0 ? 0 : first.y() * last.y() < 0 ? 1 : first.z() * last.z() < 0 ? 2 : -1;
        return new Sharing(closedSides, spots.get(first), axis < 0 ? null : spots.get(last), axis);
    }
}
