package com.thenathe.lightwork.engine.culling;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The one answer to whether a block's face is drawn, for the parts of the mod that change Sodium's. The lighting module needs faces
 * the renderer leaves out, as its lights shine on them from inside a block, and leaf culling leaves out faces the renderer
 * draws. Where both have a say, the lighting module's need comes first.
 *
 * <p>The lighting module's {@code AbstractBlockRenderContextMixin} is the only hook into Sodium's own answer. It is there whenever
 * Sodium is one that the lighting module can use, whatever the lights are set to.
 */
public final class FaceCulling {
    private static final Counter KEPT = Counter.of("culling.faces_kept_for_lights");

    private static volatile @Nullable Predicate<BlockState> needsFaces;

    private FaceCulling() {
    }

    /** Called once, by the owner of the hook into Sodium: which blocks need the faces beside them. */
    public static void keepBeside(Predicate<BlockState> needsFacesBesideIt) {
        needsFaces = needsFacesBesideIt;
    }

    /** Whether Sodium's answers come through here. */
    static boolean isHooked() {
        return needsFaces != null;
    }

    /** {@code isWanted} is the renderer's own answer for this face of the block at {@code pos}. */
    public static boolean isDrawn(boolean isWanted, BlockGetter level, BlockPos pos, BlockState state, Direction face, BlockState neighbour) {
        if (isWanted && !LeafCulling.hides(level, pos, state, face, neighbour)) {
            return true;
        }
        Predicate<BlockState> needed = needsFaces;
        boolean isNeeded = needed != null && needed.test(neighbour);
        if (isNeeded) {
            KEPT.add();
        }
        return isNeeded;
    }
}
