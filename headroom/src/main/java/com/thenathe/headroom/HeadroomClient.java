package com.thenathe.headroom;

import com.thenathe.headroom.client.ClientRows;
import com.thenathe.headroom.client.FastFiltering;
import com.thenathe.headroom.client.HalfPostEffects;
import com.thenathe.headroom.client.IdleCompilers;
import com.thenathe.headroom.client.IdleTextures;
import com.thenathe.headroom.client.LateModels;
import com.thenathe.headroom.client.MemoryTrim;
import com.thenathe.headroom.client.ServerPings;
import com.thenathe.headroom.client.SpritePixels;
import com.thenathe.headroom.client.StartupRows;
import com.thenathe.headroom.client.UsedShaders;
import com.thenathe.headroom.client.WorkerThreads;
import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.culling.CullingClient;
import com.thenathe.headroom.entity.EntityRows;
import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.headroom.meshterrain.MeshTerrainSupport;
import com.thenathe.headroom.network.client.ChunkLinkClient;
import com.thenathe.headroom.terrain.LongDistance;
import com.thenathe.headroom.terrain.TerrainRows;
import com.thenathe.litelights.api.FramePacing;
import com.thenathe.litelights.api.VulkanOnly;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

public final class HeadroomClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CullingClient.start();
        FastFiltering.start();
        MeshTerrainSupport.register();
        MobInstancing.register();
        ChunkLinkClient.register();
        FramePacing.setOn(TerrainRows.FAR_PACING.isActive());
        TerrainRows.FAR_PACING.onActiveChange(() -> FramePacing.setOn(TerrainRows.FAR_PACING.isActive()));
        WorkerThreads.setOn(StartupRows.WORKER_PRIORITY.isActive());
        StartupRows.WORKER_PRIORITY.onActiveChange(() -> WorkerThreads.setOn(StartupRows.WORKER_PRIORITY.isActive()));
        ServerPings.setOn(StartupRows.SERVER_LIST.isActive());
        StartupRows.SERVER_LIST.onActiveChange(() -> ServerPings.setOn(StartupRows.SERVER_LIST.isActive()));
        MemoryTrim memoryTrim = new MemoryTrim();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            ClientRows.useBackend(!VulkanOnly.switchedOff());
            EntityRows.useBackend(!VulkanOnly.switchedOff());
            LongDistance.explain();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            memoryTrim.tick(client);
            IdleCompilers.freeIdle(System.nanoTime());
            IdleTextures.tick(client);
            SpritePixels.tick();
        });
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> UsedShaders.joinedWorld());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            LateModels.waitAndForget();
            HeadroomCore.get().store().saveIfChanged();
            UsedShaders.save();
            LongDistance.beforeStop(client);
        });
    }

    /** Core calls this last of all, as the game still draws a screen or two after it began to stop. */
    public static void deviceClosing() {
        HalfPostEffects.closeAll();
        MobInstancing.release();
    }
}
