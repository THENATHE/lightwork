package com.thenathe.headroom;

import com.thenathe.headroom.charts.ChartControls;
import com.thenathe.headroom.charts.ChartRows;
import com.thenathe.headroom.charts.DebugPicture;
import com.thenathe.headroom.charts.GpuStamps;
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
import com.thenathe.headroom.network.client.ChunkLinkClient;
import com.thenathe.headroom.terrain.LongDistance;
import com.thenathe.headroom.terrain.MissingChunks;
import com.thenathe.headroom.terrain.TerrainRows;
import com.thenathe.headroom.vulkan.CoarseShading;
import com.thenathe.headroom.vulkan.SafeStart;
import com.thenathe.litelights.api.FramePacing;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.api.WorkNames;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

public final class HeadroomClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SafeStart.begin();
        CullingClient.start();
        FastFiltering.start();
        MobInstancing.register();
        CoarseShading.register();
        ChunkLinkClient.register();
        ChartControls.register();
        FramePacing.setOn(TerrainRows.FAR_PACING.isActive());
        TerrainRows.FAR_PACING.onActiveChange(() -> FramePacing.setOn(TerrainRows.FAR_PACING.isActive()));
        WorkerThreads.setOn(StartupRows.WORKER_PRIORITY.isActive());
        StartupRows.WORKER_PRIORITY.onActiveChange(() -> WorkerThreads.setOn(StartupRows.WORKER_PRIORITY.isActive()));
        ServerPings.setOn(StartupRows.SERVER_LIST.isActive());
        StartupRows.SERVER_LIST.onActiveChange(() -> ServerPings.setOn(StartupRows.SERVER_LIST.isActive()));
        WorkNames.setOn(ChartRows.WORK_NAMES.isActive());
        ChartRows.WORK_NAMES.onActiveChange(() -> WorkNames.setOn(ChartRows.WORK_NAMES.isActive()));
        MissingChunks missingChunks = new MissingChunks();
        TerrainRows.MISSING_CHUNKS.onActiveChange(missingChunks::startAgain);
        MemoryTrim memoryTrim = new MemoryTrim();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            ClientRows.useBackend(!VulkanOnly.switchedOff());
            EntityRows.useBackend(!VulkanOnly.switchedOff());
            ChartRows.useBackend(!VulkanOnly.switchedOff());
            LongDistance.explain();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            memoryTrim.tick(client);
            missingChunks.tick(client);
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
        GpuStamps.release();
        DebugPicture.release();
    }
}
