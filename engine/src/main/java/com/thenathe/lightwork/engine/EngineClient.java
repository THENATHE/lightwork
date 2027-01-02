package com.thenathe.lightwork.engine;

import com.thenathe.lightwork.api.FramePacing;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.engine.charts.ChartControls;
import com.thenathe.lightwork.engine.charts.ChartRows;
import com.thenathe.lightwork.engine.charts.DebugPicture;
import com.thenathe.lightwork.engine.charts.GpuStamps;
import com.thenathe.lightwork.engine.client.ClientRows;
import com.thenathe.lightwork.engine.client.FastFiltering;
import com.thenathe.lightwork.engine.client.HalfPostEffects;
import com.thenathe.lightwork.engine.client.IdleCompilers;
import com.thenathe.lightwork.engine.client.IdleTextures;
import com.thenathe.lightwork.engine.client.LateModels;
import com.thenathe.lightwork.engine.client.MemoryTrim;
import com.thenathe.lightwork.engine.client.ServerPings;
import com.thenathe.lightwork.engine.client.SpritePixels;
import com.thenathe.lightwork.engine.client.StartupRows;
import com.thenathe.lightwork.engine.client.UsedShaders;
import com.thenathe.lightwork.engine.client.WorkerThreads;
import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.culling.CullingClient;
import com.thenathe.lightwork.engine.entity.EntityRows;
import com.thenathe.lightwork.engine.entity.MobInstancing;
import com.thenathe.lightwork.engine.network.client.ChunkLinkClient;
import com.thenathe.lightwork.engine.terrain.LongDistance;
import com.thenathe.lightwork.engine.terrain.MissingChunks;
import com.thenathe.lightwork.engine.terrain.TerrainRows;
import com.thenathe.lightwork.engine.vulkan.CoarseShading;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

public final class EngineClient implements ClientModInitializer {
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
            EngineCore.get().store().saveIfChanged();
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
