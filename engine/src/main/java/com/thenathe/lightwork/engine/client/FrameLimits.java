package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;

/** Fewer frames while nobody looks at them, and while there is something better to do. */
public final class FrameLimits {
    private static final Counter LOADING = Counter.of("client.loading_screen_cap.frames");
    private static final Counter UNFOCUSED = Counter.of("client.unfocused_fps.frames");
    private static final int LOADING_LIMIT = 30;

    private FrameLimits() {
    }

    public static int whileLoading(Minecraft client, int limit) {
        if (limit <= LOADING_LIMIT || !StartupRows.LOADING_SCREEN_CAP.isActive() || !isLoading(client)) {
            return limit;
        }
        LOADING.add();
        return LOADING_LIMIT;
    }

    private static boolean isLoading(Minecraft client) {
        return client.gui.overlay() instanceof LoadingOverlay || client.gui.screen() instanceof LevelLoadingScreen;
    }

    public static int whileUnfocused(Minecraft client, int limit) {
        if (!ClientRows.UNFOCUSED_FPS.isActive() || client.isWindowActive() || limit <= ClientRows.UNFOCUSED_LIMIT.get()) {
            return limit;
        }
        UNFOCUSED.add();
        return ClientRows.UNFOCUSED_LIMIT.get();
    }
}
