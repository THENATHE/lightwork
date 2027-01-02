package com.thenathe.lightwork.farterrain.land;

import com.thenathe.lightwork.api.LightworkMod;
import com.thenathe.lightwork.farterrain.seed.CellRoads;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Who knows which roads and village streets are planned on land that doesn't exist yet
 * (docs/FAR-TERRAIN.md, "Roads and village paths"): Milestones, which plans its roads from the seed
 * and tells them ahead of the chunks. In single player and on a LAN world's host it is asked in
 * this game ({@link MilestonesRoads}); on a server there is nobody to ask from here.
 */
interface RoadSource {
    /** The roads and streets of a cell. Never waits: the answer comes later, on whichever thread has it. */
    CompletableFuture<CellRoads> ask(int cellX, int cellZ);

    /** The source for the world being played, or null where nothing plans roads or it can't be asked. */
    static @Nullable RoadSource forWorld(ClientLevel level) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || !FabricLoader.getInstance().isModLoaded("milestones")) {
            return null;
        }
        ServerLevel world = server.getLevel(level.dimension());
        if (world == null) {
            return null;
        }
        try {
            return MilestonesRoads.of(world);
        } catch (LinkageError older) {
            LightworkMod.LOG.info("Far terrain: this Milestones doesn't tell its planned roads (0.4.2 and later do), so predicted land shows none");
            return null;
        }
    }
}
