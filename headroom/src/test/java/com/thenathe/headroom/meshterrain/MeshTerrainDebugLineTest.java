package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.Setting;
import com.thenathe.headroom.core.StartedRows;
import com.thenathe.headroom.core.Switch;
import com.thenathe.headroom.meshterrain.RecentPasses.Outcome;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MeshTerrainDebugLineTest {
    private static final long SECOND = TimeUnit.SECONDS.toNanos(1);

    @TempDir
    Path folder;

    @Test
    @DisplayName("while the row is on, the line says what became of the terrain")
    void followsThePasses() {
        Optimization row = start(Optimization.automatic("test.mesh").awaitingNumber());
        pick(row, Switch.ON);
        assertEquals("on, rendering", MeshTerrainDebugLine.describe(row, Outcome.DRAWN));
        assertEquals("on, failed", MeshTerrainDebugLine.describe(row, Outcome.NOT_DRAWN));
        assertEquals("on", MeshTerrainDebugLine.describe(row, Outcome.NOTHING_TO_DRAW));

        row.setLimitation("without a pipeline: reason");
        assertEquals("on, rendering", MeshTerrainDebugLine.describe(row, Outcome.DRAWN));
        assertEquals("on, failed", MeshTerrainDebugLine.describe(row, Outcome.NOT_DRAWN));
    }

    @Test
    @DisplayName("off says nothing else, also after a failure")
    void offIsOnlyOff() {
        Optimization row = start(Optimization.automatic("test.mesh").awaitingNumber());
        for (Switch option : new Switch[] {Switch.OFF, Switch.AUTOMATIC}) {
            pick(row, option);
            assertEquals("off", MeshTerrainDebugLine.describe(row, Outcome.DRAWN));
        }
        row.fail("a test asked for this");
        for (Switch option : new Switch[] {Switch.OFF, Switch.AUTOMATIC}) {
            pick(row, option);
            assertEquals("off", MeshTerrainDebugLine.describe(row, Outcome.NOT_DRAWN));
        }
    }

    @Test
    @DisplayName("a row that is on and can't run has failed, whatever was drawn just before")
    void failsWithTheRow() {
        Optimization broken = start(Optimization.automatic("test.broken").awaitingNumber());
        pick(broken, Switch.ON);
        broken.fail("a test asked for this");
        assertEquals("on, failed", MeshTerrainDebugLine.describe(broken, Outcome.DRAWN));

        Optimization unavailable = start(Optimization.automatic("test.unavailable").awaitingNumber());
        pick(unavailable, Switch.ON);
        unavailable.setUnavailable("no VK_EXT_mesh_shader");
        assertEquals("on, failed", MeshTerrainDebugLine.describe(unavailable, Outcome.NOT_DRAWN));

        Optimization waiting = start(Optimization.automatic("test.waiting").awaitingNumber().mixins("test.Mixin"));
        pick(waiting, Switch.ON);
        assertEquals("on, failed", MeshTerrainDebugLine.describe(waiting, Outcome.NOT_DRAWN));
    }

    @Test
    @DisplayName("Automatic shows what happens once it turns mesh terrain on")
    void automaticCanBeOn() {
        Optimization row = start(Optimization.automatic("test.mesh"));
        assertEquals("on, rendering", MeshTerrainDebugLine.describe(row, Outcome.DRAWN));
    }

    @Test
    @DisplayName("only a draw of the last moments counts as drawn")
    void remembersTheLastPasses() {
        RecentPasses passes = new RecentPasses();
        assertEquals(Outcome.NOT_DRAWN, passes.outcome(0, () -> true));

        passes.finish(SECOND);
        assertEquals(Outcome.NOTHING_TO_DRAW, passes.outcome(SECOND, () -> true));

        passes.drew();
        passes.finish(2 * SECOND);
        assertEquals(Outcome.DRAWN, passes.outcome(3 * SECOND, () -> true));
        assertEquals(Outcome.NOT_DRAWN, passes.outcome(5 * SECOND, () -> true));
        assertEquals(Outcome.NOTHING_TO_DRAW, passes.outcome(5 * SECOND, () -> false));
    }

    @Test
    @DisplayName("what is left to Sodium only matters if nothing is drawn")
    void toleratesSomeLeftToSodium() {
        RecentPasses passes = new RecentPasses();
        passes.left();
        passes.finish(SECOND);
        assertEquals(Outcome.NOT_DRAWN, passes.outcome(SECOND, () -> true));

        passes.drew();
        passes.left();
        passes.finish(2 * SECOND);
        assertEquals(Outcome.DRAWN, passes.outcome(2 * SECOND, () -> true));
    }

    private Optimization start(Optimization.Builder builder) {
        Optimization row = builder.build();
        StartedRows.withMods(folder).register(row);
        return row;
    }

    @SuppressWarnings("unchecked")
    private static void pick(Optimization row, Switch option) {
        ((Setting<Switch>) row.setting()).set(option);
    }
}
