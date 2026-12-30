package com.thenathe.litelights.render.gridrays;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The shared block spaces of one chunk section, while a worker builds it. A ray only looks at the shapes of the blocks it
 * passes through, so what sticks out of a space (a torch on a slab, a rail that goes on to the next post) is put into the
 * block it reaches into as well, beside what that block has itself. Where that block is in another section, the section is
 * told by {@link Overhang}.
 */
final class SpacesOfSection {
    /**
     * What reaches into a block from a shared space beside it.
     *
     * @param section the section of the block that is reached into
     * @param block   which of its blocks that is, by {@link GridFormat#blockIndex}
     * @param shapes  by their place from the corner of that block
     * @param code    a number that is the same for the same shapes
     */
    record Overhang(long section, int block, BlockShapes shapes, int code) {
        boolean isSameAs(Overhang other) {
            return section == other.section && block == other.block && code == other.code;
        }
    }

    /** What the section's encoder is told of a block with a kind. */
    @FunctionalInterface
    interface Output {
        void put(int block, int code, int sort);
    }

    /** What is asked about kinds and ordinary blocks; {@link SharedKinds} in the game. */
    interface Kinds {
        int codeOf(BlockShapes shapes, int sway);

        /** The code of an ordinary block and its shapes. */
        int codeOfOrdinary(BlockState state);

        BlockShapes ordinary(BlockState state, int block);
    }

    private final Kinds kinds;
    private final long section;
    private final Int2ObjectLinkedOpenHashMap<SharedKinds.Space> spaces = new Int2ObjectLinkedOpenHashMap<>();
    private final Int2ObjectLinkedOpenHashMap<BlockShapes> reachedInto = new Int2ObjectLinkedOpenHashMap<>();
    private final List<Overhang> overhangs = new ArrayList<>();

    /** {@code fromOutside} is what the sections around this one have reaching into it. */
    SpacesOfSection(Kinds kinds, long section, List<Overhang> fromOutside) {
        this.kinds = kinds;
        this.section = section;
        for (Overhang overhang : fromOutside) {
            reachedInto.merge(overhang.block(), overhang.shapes(), BlockShapes::and);
        }
    }

    boolean isEmpty() {
        return spaces.isEmpty();
    }

    void add(int block, SharedKinds.Space space) {
        spaces.put(block, space);
        for (int stepY = -1; stepY <= 1; stepY++) {
            for (int stepZ = -1; stepZ <= 1; stepZ++) {
                for (int stepX = -1; stepX <= 1; stepX++) {
                    if ((stepX | stepY | stepZ) != 0) {
                        addOverhang(block, space.shapes().reachingInto(stepX, stepY, stepZ), stepX, stepY, stepZ);
                    }
                }
            }
        }
    }

    private void addOverhang(int block, BlockShapes shapes, int stepX, int stepY, int stepZ) {
        if (shapes.isEmpty()) {
            return;
        }
        int x = (block & 15) + stepX;
        int y = (block >> 8) + stepY;
        int z = (block >> 4 & 15) + stepZ;
        long reached = SectionPos.offset(section, x >> 4, y >> 4, z >> 4);
        int blockThere = GridFormat.blockIndex(x & 15, y & 15, z & 15);
        overhangs.add(new Overhang(reached, blockThere, shapes, kinds.codeOf(shapes, 0)));
        if (reached == section) {
            reachedInto.merge(blockThere, shapes, BlockShapes::and);
        }
    }

    /** Hands over every shared space and every block that something of one reaches into. {@code blocks} has the section's own blocks. */
    void put(IntFunction<BlockState> blocks, Output output) {
        IntLinkedOpenHashSet all = new IntLinkedOpenHashSet(spaces.keySet());
        all.addAll(reachedInto.keySet());
        all.forEach((int block) -> {
            BlockShapes reaching = reachedInto.getOrDefault(block, BlockShapes.NONE);
            SharedKinds.Space space = spaces.get(block);
            if (space == null) {
                BlockState state = blocks.apply(block);
                if (kinds.codeOfOrdinary(state) == GridFormat.CODE_SOLID) {
                    return;
                }
                space = new SharedKinds.Space(kinds.ordinary(state, block), 0, GridFormat.BLOCK_SPECIAL);
            }
            int code = reaching.isEmpty() ? GridFormat.CODE_NOTHING : kinds.codeOf(space.shapes().and(reaching), 0);
            int sort = GridFormat.BLOCK_SPECIAL;
            if (code == GridFormat.CODE_NOTHING) {
                // nothing reaches in, or it is too much for one block together with what is there
                code = kinds.codeOf(space.shapes(), space.sway());
                sort = space.sort();
            }
            if (code != GridFormat.CODE_NOTHING) {
                output.put(block, code, sort);
            }
        });
    }

    /** What reaches out of the section's shared spaces, also into other blocks of the section itself. */
    List<Overhang> overhangs() {
        return overhangs;
    }
}
