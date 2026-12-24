package com.thenathe.headroom.core;

import com.thenathe.headroom.client.ClientRows;
import com.thenathe.headroom.client.StartupRows;
import com.thenathe.headroom.culling.CullingRows;
import com.thenathe.headroom.entity.EntityRows;
import com.thenathe.headroom.meshterrain.MeshTerrainRows;
import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.profiler.ProfilerRows;
import com.thenathe.headroom.server.ServerRows;
import com.thenathe.headroom.terrain.TerrainRows;
import com.thenathe.headroom.world.WorldRows;

/** Every row there is. */
final class Rows {
    /** Compares every checked optimization with the game's own answer, see {@link CheckMode}. */
    private static final Setting<Boolean> CHECK_MODE = Setting.toggle("check_mode", false);

    private Rows() {
    }

    static void registerAll(HeadroomCore core) {
        CheckMode.follow(core.store().register(CHECK_MODE));
        ClientRows.register(core);
        CullingRows.register(core);
        StartupRows.register(core);
        EntityRows.register(core);
        MeshTerrainRows.register(core);
        TerrainRows.register(core);
        ServerRows.register(core);
        NetworkRows.register(core);
        WorldRows.register(core);
        ProfilerRows.register(core);
    }
}
