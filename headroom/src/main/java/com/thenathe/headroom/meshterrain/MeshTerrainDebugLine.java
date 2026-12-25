package com.thenathe.headroom.meshterrain;

import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.RowStatus;
import com.thenathe.headroom.core.Switch;
import com.thenathe.headroom.meshterrain.RecentPasses.Outcome;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.client.gui.components.debug.DebugGroups;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;

/** The line about mesh terrain on the debug screen. */
public final class MeshTerrainDebugLine {
    public static final String NAME = "Lightwork mesh terrain";

    private MeshTerrainDebugLine() {
    }

    /** In the group where Sodium names how it draws terrain. Without Sodium there is nothing to say. */
    public static void add(DebugScreenDisplayer displayer) {
        if (HeadroomCore.get().mods().isInstalled("sodium")) {
            String state = describe(MeshTerrainRows.MESH_TERRAIN, RecentPasses.OF_THE_GAME.outcome(System.nanoTime(), MeshTerrainDebugLine::isTerrainInView));
            displayer.addFactToGroup(DebugGroups.PERFORMANCE_IMPACTORS, NAME, fact -> fact.value(state));
        }
    }

    private static boolean isTerrainInView() {
        try {
            SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
            return renderer != null && renderer.getVisibleChunkCount() > 0;
        } catch (LinkageError changedSodium) {
            return true;
        }
    }

    static String describe(Optimization row, Outcome passes) {
        // a row that failed or can't run says so also while it is set to off
        Object chosen = row.setting().get();
        if (chosen == Switch.OFF || chosen == Switch.AUTOMATIC && row.isAwaitingNumber()) {
            return "off";
        }
        return switch (row.status()) {
            case RowStatus.On ignored -> describe(passes);
            case RowStatus.Partly ignored -> describe(passes);
            default -> "on, failed";
        };
    }

    private static String describe(Outcome passes) {
        return switch (passes) {
            case DRAWN -> "on, rendering";
            case NOTHING_TO_DRAW -> "on";
            case NOT_DRAWN -> "on, failed";
        };
    }
}
