package com.thenathe.vibrancyvulkanized;

import com.thenathe.vibrancyvulkanized.compat.SodiumGate;
import com.thenathe.vibrancyvulkanized.config.VibrancyConfig;
import net.fabricmc.api.ClientModInitializer;
import net.typho.vibrancy.Vibrancy;

/** Starts Vibrancy where it can run. Its settings are loaded either way, so that they are kept and can say what is missing. */
public final class VibrancyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        VibrancyConfig.init();

        if (SodiumGate.isOpen()) {
            new Vibrancy().onInitializeClient();
        }
    }
}
