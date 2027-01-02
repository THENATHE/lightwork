package com.thenathe.lightwork.engine.culling;

import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Leaves out what can hardly be seen inside of trees, while chunks are meshed. Sodium's meshes and those that rays are
 * traced against both ask here, so a leaf looks the same to both. {@link LeafRules} decides, on every meshing thread.
 */
public final class LeafCulling {
    @FunctionalInterface
    public interface SectionVisitor {
        void visit(int x, int y, int z);
    }

    private static final Counter HIDDEN = Counter.of("culling.leaves.faces_hidden");
    private static final Counter DRAWN = Counter.of("culling.leaves.faces_drawn");
    private static final Counter OPAQUE = Counter.of("culling.leaves.blocks_without_holes");

    private static final ThreadLocal<View> VIEWS = ThreadLocal.withInitial(View::new);

    /** What is done now, so {@link LeafMode#NONE} while the row is off or stands down. */
    private static volatile LeafMode mode = LeafMode.NONE;
    private static volatile boolean keepsHiddenFaces;

    private LeafCulling() {
    }

    public static LeafMode mode() {
        return mode;
    }

    /** Returns whether it was another one. */
    static boolean setMode(LeafMode newMode) {
        boolean isOther = mode != newMode;
        mode = newMode;
        return isOther;
    }

    /**
     * For tests: leaves go on without their holes, but no face is left out. In the solid modes the picture has to stay the
     * same. Chunks have to be meshed again by the caller.
     */
    public static void keepHiddenFaces(boolean isKept) {
        keepsHiddenFaces = isKept;
    }

    /** Whether the leaf {@code state} at {@code pos} goes without a face that would be drawn otherwise. */
    static boolean hides(BlockGetter level, BlockPos pos, BlockState state, Direction face, BlockState neighbour) {
        LeafMode current = mode;
        if (current == LeafMode.NONE || !isLeaves(state)) {
            return false;
        }
        boolean isHidden = isLeaves(neighbour) && !keepsHiddenFaces && LeafRules.isHidden(current, view(level, pos), face);
        (isHidden ? HIDDEN : DRAWN).add();
        return isHidden;
    }

    /** Whether the block is a leaf that is drawn without its holes. */
    public static boolean isOpaque(BlockGetter level, BlockPos pos, BlockState state) {
        LeafMode current = mode;
        if (current == LeafMode.NONE || current == LeafMode.HOLLOW || !isLeaves(state)) {
            return false;
        }
        boolean isOpaque = LeafRules.isOpaque(current, view(level, pos), 0, 0, 0);
        if (isOpaque) {
            OPAQUE.add();
        }
        return isOpaque;
    }

    /**
     * The game meshes the sections within one block of a change again. A leaf's faces depend on blocks up to two away, so
     * this names the sections it misses: those with a leaf two blocks from {@code changed} and another leaf in between.
     */
    public static void forEachFartherSection(BlockGetter level, BlockPos changed, SectionVisitor visitor) {
        if (mode == LeafMode.NONE) {
            return;
        }
        for (Direction direction : Direction.values()) {
            BlockPos between = changed.relative(direction);
            BlockPos leaf = changed.relative(direction, 2);
            if (SectionPos.asLong(between) != SectionPos.asLong(leaf) && isLeaves(level.getBlockState(between)) && isLeaves(level.getBlockState(leaf))) {
                visitor.visit(SectionPos.blockToSectionCoord(leaf.getX()), SectionPos.blockToSectionCoord(leaf.getY()),
                        SectionPos.blockToSectionCoord(leaf.getZ()));
            }
        }
    }

    private static boolean isLeaves(BlockState state) {
        return state.getBlock() instanceof LeavesBlock || state.is(BlockTags.LEAVES);
    }

    private static View view(BlockGetter level, BlockPos center) {
        View view = VIEWS.get();
        view.level = level;
        view.center = center;
        return view;
    }

    private static final class View implements LeafRules.Surroundings {
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private @Nullable BlockGetter level;
        private @Nullable BlockPos center;

        @Override
        public LeafRules.Kind at(int x, int y, int z) {
            BlockState state = level.getBlockState(pos.setWithOffset(center, x, y, z));
            if (isLeaves(state)) {
                return LeafModels.isFullBlock(state) ? LeafRules.Kind.LEAVES : LeafRules.Kind.LOOSE_LEAVES;
            }
            return state.isSolidRender() ? LeafRules.Kind.SOLID : LeafRules.Kind.OTHER;
        }
    }
}
