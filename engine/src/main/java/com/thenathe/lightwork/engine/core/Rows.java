package com.thenathe.lightwork.engine.core;

import com.thenathe.lightwork.engine.charts.ChartRows;
import com.thenathe.lightwork.engine.client.ClientRows;
import com.thenathe.lightwork.engine.client.StartupRows;
import com.thenathe.lightwork.engine.culling.CullingRows;
import com.thenathe.lightwork.engine.entity.EntityRows;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.profiler.ProfilerRows;
import com.thenathe.lightwork.engine.server.ServerRows;
import com.thenathe.lightwork.engine.terrain.TerrainRows;
import com.thenathe.lightwork.engine.world.WorldRows;

/** Every row there is. */
final class Rows {
    /** Compares every checked optimization with the game's own answer, see {@link CheckMode}. */
    private static final Setting<Boolean> CHECK_MODE = Setting.toggle("check_mode", false);

    private Rows() {
    }

    static void registerAll(EngineCore core) {
        CheckMode.follow(core.store().register(CHECK_MODE));
        ClientRows.register(core);
        CullingRows.register(core);
        StartupRows.register(core);
        EntityRows.register(core);
        TerrainRows.register(core);
        ServerRows.register(core);
        NetworkRows.register(core);
        WorldRows.register(core);
        ProfilerRows.register(core);
        ChartRows.register(core);
    }
}
