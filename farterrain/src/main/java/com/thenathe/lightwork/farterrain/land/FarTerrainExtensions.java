package com.thenathe.lightwork.farterrain.land;

import com.thenathe.lightwork.api.LightworkMod;
import com.thenathe.lightwork.farterrain.api.BlockRewrite;
import com.thenathe.lightwork.farterrain.api.FarTerrainPlugin;
import com.thenathe.lightwork.farterrain.api.FarTerrainRegistrar;
import com.thenathe.lightwork.farterrain.api.PredictedSquare;
import com.thenathe.lightwork.farterrain.api.PredictionProvider;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What other mods add to far terrain through its API (com.thenathe.lightwork.farterrain.api): the
 * block rewrites applied as chunks are stored, and the providers that add to predicted land. Each
 * runs guarded: one that throws is logged with its mod's name and dropped, and far terrain goes on
 * without it.
 */
@SuppressWarnings("deprecation")
public final class FarTerrainExtensions {
    private static final List<Rewrite> REWRITES = new CopyOnWriteArrayList<>();
    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static volatile boolean loaded;

    private record Rewrite(String mod, BlockRewrite rewrite) {
    }

    private record Provider(String mod, PredictionProvider provider) {
    }

    private FarTerrainExtensions() {
    }

    /** Calls every mod's far terrain entrypoint, once. */
    static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        for (EntrypointContainer<FarTerrainPlugin> container : FabricLoader.getInstance().getEntrypointContainers(FarTerrainPlugin.ENTRYPOINT,
            FarTerrainPlugin.class)) {
            hookIn(container.getProvider().getMetadata().getId(), container::getEntrypoint);
        }
        // mods made for 2.2.3 and earlier
        for (EntrypointContainer<com.thenathe.litelights.farterrain.api.FarTerrainPlugin> container : FabricLoader.getInstance()
            .getEntrypointContainers(com.thenathe.litelights.farterrain.api.FarTerrainPlugin.ENTRYPOINT,
                com.thenathe.litelights.farterrain.api.FarTerrainPlugin.class)) {
            hookIn(container.getProvider().getMetadata().getId(), () -> com.thenathe.litelights.farterrain.api.FarTerrainPlugin.of(container.getEntrypoint()));
        }
    }

    /** Lets a mod's plugin register what it has. Public for the tests. */
    public static void hookIn(String mod, Supplier<FarTerrainPlugin> plugin) {
        try {
            plugin.get().registerFarTerrain(new FarTerrainRegistrar() {
                @Override
                public void blockRewrite(BlockRewrite rewrite) {
                    REWRITES.add(new Rewrite(mod, rewrite));
                }

                @Override
                public void predictionProvider(PredictionProvider provider) {
                    PROVIDERS.add(new Provider(mod, provider));
                }
            });
            LightworkMod.LOG.info("Far terrain: {} hooks in", mod);
        } catch (RuntimeException | LinkageError failure) {
            LightworkMod.LOG.error("Far terrain: {}'s hook failed and is left out", mod, failure);
        }
    }

    /** Whether any mod rewrites stored blocks. */
    public static boolean rewriting() {
        return !REWRITES.isEmpty();
    }

    /** The block to store at (x, y, z): every rewrite in turn. */
    public static BlockState rewrite(BlockState state, int x, int y, int z) {
        BlockState result = state;
        for (Rewrite rewrite : REWRITES) {
            try {
                BlockState changed = rewrite.rewrite().rewrite(result, x, y, z);
                if (changed != null) {
                    result = changed;
                }
            } catch (RuntimeException failure) {
                REWRITES.remove(rewrite);
                LightworkMod.LOG.error("Far terrain: {}'s block rewrite failed and is left out", rewrite.mod(), failure);
            }
        }
        return result;
    }

    /** Whether any mod adds to predicted land. */
    public static boolean predicting() {
        return !PROVIDERS.isEmpty();
    }

    /** Every provider's additions to a square of predicted land. */
    public static void predict(PredictedSquare square) {
        for (Provider provider : PROVIDERS) {
            try {
                provider.provider().addTo(square);
            } catch (RuntimeException failure) {
                PROVIDERS.remove(provider);
                LightworkMod.LOG.error("Far terrain: {}'s prediction provider failed and is left out", provider.mod(), failure);
            }
        }
    }

    /** For tests: what is registered goes. */
    public static void clear() {
        REWRITES.clear();
        PROVIDERS.clear();
    }

    /** For tests: registers as a mod's entrypoint would. */
    public static void add(String mod, BlockRewrite rewrite, PredictionProvider provider) {
        if (rewrite != null) {
            REWRITES.add(new Rewrite(mod, rewrite));
        }
        if (provider != null) {
            PROVIDERS.add(new Provider(mod, provider));
        }
    }
}
