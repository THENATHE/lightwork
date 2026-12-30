package com.thenathe.litelights.render.compat;

import com.thenathe.litelights.api.SharedBlocks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@link SharedSpaces} for the lamps, which are looked for in every chunk section that is built. Most have no shared space,
 * and going through their blocks for one would cost every one of them. Joinery's client says which do: it updates each
 * space that arrives or changes ({@link SharedSpaces#rebuildsUnchangedBlock}). Render thread only.
 */
public final class SharedSections implements SharedBlocks.Source {
    private static final SharedSections INSTANCE = new SharedSections(SharedSpaces.get());

    private final SharedSpaces spaces;
    /** Those that have or had a shared space. */
    private final LongOpenHashSet sections = new LongOpenHashSet();
    private WeakReference<Level> level = new WeakReference<>(null);

    SharedSections(SharedSpaces spaces) {
        this.spaces = spaces;
    }

    /** Once, from core. Without Joinery the lamps go on asking nobody. */
    public static void register() {
        if (INSTANCE.spaces.active()) {
            SharedBlocks.setSource(INSTANCE);
        }
    }

    public static SharedSections get() {
        return INSTANCE;
    }

    /** A block was updated to what it was before, which is how a shared space that came or changed makes itself known. */
    public void onUnchangedBlock(Level updated, BlockPos pos, BlockState state) {
        if (level.get() != updated) {
            level = new WeakReference<>(updated);
            sections.clear();
        }
        if (spaces.isShared(updated, pos, state)) {
            sections.add(SectionPos.asLong(pos));
        }
    }

    @Override
    public boolean mayBeIn(long section) {
        return !sections.isEmpty() && sections.contains(section);
    }

    @Override
    public List<SharedBlocks.Piece> at(Level level, BlockPos pos, BlockState host) {
        if (!spaces.isShared(level, pos, host)) {
            return List.of();
        }
        List<SharedBlocks.Piece> pieces = new ArrayList<>();
        spaces.forEachPiece(level, pos, host, (state, x, y, z) -> pieces.add(new SharedBlocks.Piece(state, x, y, z)));
        return pieces;
    }
}
