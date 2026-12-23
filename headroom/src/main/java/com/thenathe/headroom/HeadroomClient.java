package com.thenathe.headroom;

import com.thenathe.headroom.client.ClientRows;
import com.thenathe.headroom.client.HalfPostEffects;
import com.thenathe.headroom.client.IdleCompilers;
import com.thenathe.headroom.client.MemoryTrim;
import com.thenathe.headroom.client.UsedShaders;
import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.culling.CullingClient;
import com.thenathe.headroom.entity.EntityRows;
import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.headroom.meshterrain.MeshTerrainSupport;
import com.thenathe.headroom.network.client.ChunkLinkClient;
import com.thenathe.litelights.api.VulkanOnly;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

public final class HeadroomClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CullingClient.start();
        MeshTerrainSupport.register();
        MobInstancing.register();
        ChunkLinkClient.register();
        MemoryTrim memoryTrim = new MemoryTrim();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            ClientRows.useBackend(!VulkanOnly.switchedOff());
            EntityRows.useBackend(!VulkanOnly.switchedOff());
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            memoryTrim.tick(client);
            IdleCompilers.freeIdle(System.nanoTime());
        });
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> UsedShaders.joinedWorld());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            HeadroomCore.get().store().saveIfChanged();
            UsedShaders.save();
        });
    }

    /** Core calls this last of all, as the game still draws a screen or two after it began to stop. */
    public static void deviceClosing() {
        HalfPostEffects.closeAll();
        MobInstancing.release();
    }
}
