package com.thenathe.lightwork.lighting;

import com.thenathe.lightwork.lighting.compat.SodiumGate;
import com.thenathe.lightwork.lighting.config.LightingConfig;
import net.fabricmc.api.ClientModInitializer;

/** Starts the lighting module where it can run. Its settings are loaded either way, so that they are kept and can say what is missing. */
public final class LightingClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        LightingConfig.init();

        if (SodiumGate.isOpen()) {
            new Lighting().onInitializeClient();
        }
    }
}
