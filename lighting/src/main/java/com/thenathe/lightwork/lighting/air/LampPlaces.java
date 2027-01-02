package com.thenathe.lightwork.lighting.air;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.resources.ShadowCasters;
import java.util.Map;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Where in a section the blocks are that any kind of light comes from. Noted by the thread that builds the section's mesh while
 * it goes through the blocks anyway, so that the render thread only has to look at those few. What kinds there are can change
 * with the resource packs: {@link #isCurrent} is false from then on, and every block has to be looked at.
 */
public final class LampPlaces {
    /** How many there are in a section. */
    public static final int BLOCKS = SectionAir.SIZE * SectionAir.SIZE * SectionAir.SIZE;
    /** For a section without any blocks. */
    static final LampPlaces NONE = new LampPlaces(null, null);

    /** A bit for each block, in the order that {@link #next} goes through them. Null if there are none. */
    private final long @Nullable [] places;
    private final @Nullable Kinds kinds;

    private LampPlaces(long @Nullable [] places, @Nullable Kinds kinds) {
        this.places = places;
        this.kinds = kinds;
    }

    private record Kinds(Map<BlockState, ?> raytraced, Map<BlockState, ?> subtle, Map<BlockState, ?> casters) {
        static Kinds now() {
            return new Kinds(BlockLightType.Raytraced.registry, BlockLightType.Subtle.registry, ShadowCasters.casters());
        }

        boolean contain(BlockState state) {
            return raytraced.containsKey(state) || subtle.containsKey(state) || casters.containsKey(state);
        }

        boolean areCurrent() {
            return raytraced == BlockLightType.Raytraced.registry && subtle == BlockLightType.Subtle.registry && casters == ShadowCasters.casters();
        }
    }

    /** For one thread and one section. */
    static final class Finder implements ClosedStates.SectionStates {
        private final ClosedStates.SectionStates section;
        private final Kinds kinds = Kinds.now();
        private long @Nullable [] places;
        private @Nullable BlockState last;
        private boolean isLastLamp;

        /** Hands out the blocks of {@code section}, and notes the lamps among those it is asked for. */
        Finder(ClosedStates.SectionStates section) {
            this.section = section;
        }

        @Override
        public BlockState get(int x, int y, int z) {
            BlockState state = section.get(x, y, z);

            if (state != last) {
                last = state;
                isLastLamp = kinds.contain(state);
            }

            if (isLastLamp) {
                if (places == null) {
                    places = new long[BLOCKS / Long.SIZE];
                }

                int index = indexOf(x, y, z);
                places[index >> 6] |= 1L << index;
            }

            return state;
        }

        LampPlaces found() {
            return new LampPlaces(places, kinds);
        }
    }

    /** Whether what counts as a lamp is still the same as when these were found. */
    public boolean isCurrent() {
        return kinds == null || kinds.areCurrent();
    }

    /** The first place from {@code index} on, or -1 if there is no other. */
    public int next(int index) {
        for (int word = index >> 6; places != null && word < places.length; word++) {
            long left = word == index >> 6 ? places[word] & -1L << index : places[word];

            if (left != 0L) {
                return word * Long.SIZE + Long.numberOfTrailingZeros(left);
            }
        }

        return -1;
    }

    private static int indexOf(int x, int y, int z) {
        return x << 8 | y << 4 | z;
    }

    public static int x(int index) {
        return index >> 8;
    }

    public static int y(int index) {
        return index >> 4 & 15;
    }

    public static int z(int index) {
        return index & 15;
    }
}
