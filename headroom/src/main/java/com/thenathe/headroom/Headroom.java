package com.thenathe.headroom;

import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.network.NetworkWork;
import com.thenathe.headroom.network.Traffic;
import com.thenathe.headroom.profiler.Profiler;
import com.thenathe.headroom.profiler.ProfilerRows;
import com.thenathe.headroom.profiler.Stage;
import com.thenathe.headroom.server.ServerWork;
import com.thenathe.headroom.world.WorldWork;
import java.util.stream.Collectors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The start on clients and dedicated servers. Nothing here or in {@link com.thenathe.headroom.core} may name a client class. */
public final class Headroom implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final Stage SERVER_TICK = Stage.of("server.tick");

    private static long tickBegun;

    @Override
    public void onInitialize() {
        HeadroomCore core = HeadroomCore.get();
        core.checkPatches();
        ServerWork.register();
        NetworkWork.register();
        WorldWork.register();
        if (ProfilerRows.PROFILER.isActive()) {
            Profiler.wake(FabricLoader.getInstance().getGameDir());
            ServerTickEvents.START_SERVER_TICK.register(server -> tickBegun = SERVER_TICK.begin());
            ServerTickEvents.END_SERVER_TICK.register(server -> {
                SERVER_TICK.end(tickBegun);
                Profiler.tick();
            });
        }
        if (ProfilerRows.NETWORK.isActive()) {
            Traffic.start(FabricLoader.getInstance().getGameDir());
        }
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
            core.listRowsInFile();
        }
        LOGGER.info("Headroom: {}", core.rows().stream().map(Headroom::describe).collect(Collectors.joining("; ")));
    }

    private static String describe(Optimization row) {
        return row.id() + " " + row.status().describe();
    }
}
