package com.thenathe.lightwork.farterrain.seedhelper;

import com.thenathe.lightwork.api.LightworkMod;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

/**
 * How another mod says that it changed this server's structure rules after the server had started:
 * a {@code Consumer<MinecraftServer>} in Fabric's object share, under {@link #KEY}, so the caller
 * needs nothing of Lightwork's (docs/FAR-TERRAIN-API.md). It returns at once and never throws. Mods made for 2.2.3 and
 * earlier look for it under {@link #FORMER_KEY}.
 */
public final class RulesSignal {
    public static final String KEY = "lightwork:generation_rules_changed";
    static final String FORMER_KEY = "litelights:generation_rules_changed";

    private RulesSignal() {
    }

    /** Puts the consumer in the share; {@code changed} is run with the server whose rules changed, on the caller's thread. */
    public static void listen(Consumer<MinecraftServer> changed) {
        Consumer<MinecraftServer> guarded = server -> {
            try {
                changed.accept(server);
            } catch (RuntimeException failure) {
                LightworkMod.LOG.warn("Couldn't take the news that the server's structure rules changed", failure);
            }
        };
        FabricLoader.getInstance().getObjectShare().put(KEY, guarded);
        FabricLoader.getInstance().getObjectShare().put(FORMER_KEY, guarded);
    }
}
