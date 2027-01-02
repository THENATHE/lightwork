package com.thenathe.lightwork.engine;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.network.NetworkWork;
import com.thenathe.lightwork.engine.network.Traffic;
import com.thenathe.lightwork.engine.profiler.Profiler;
import com.thenathe.lightwork.engine.profiler.ProfilerRows;
import com.thenathe.lightwork.engine.profiler.Stage;
import com.thenathe.lightwork.engine.server.ServerWork;
import com.thenathe.lightwork.engine.world.WorldWork;
import java.util.stream.Collectors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The start on clients and dedicated servers. Nothing here or in {@link com.thenathe.lightwork.engine.core} may name a client class. */
public final class Engine implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Stage SERVER_TICK = Stage.of("server.tick");

    private static long tickBegun;

    @Override
    public void onInitialize() {
        EngineCore core = EngineCore.get();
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
        LOGGER.info("Lightwork engine: {}", core.rows().stream().map(Engine::describe).collect(Collectors.joining("; ")));
    }

    private static String describe(Optimization row) {
        return row.id() + " " + row.status().describe();
    }
}
