package com.thenathe.litelights.render.feature.farterrain.seed;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

/**
 * Everything land is predicted from for one world and dimension: the seed, the dimension's own
 * noise generator (its settings, router and biome source) and the random state made from both. In
 * single player these are the integrated server's own objects; on a server they are built from the
 * client's own data ({@link InstalledGenerationData}), which may not be the server's.
 *
 * <p>The seed is never written to the log: {@link #toString} leaves it out.
 *
 * @param fromWorld true when made from the integrated server's own generator (single player or the
 *                  LAN host), false when made from the client's installed data for a server
 * @param access    the same registries as a registry access, which the game's features ask a
 *                  world for ({@link Decorations})
 * @param templates the structure templates that villages and other structures built from pieces
 *                  are assembled from: the integrated server's own, or on a server those of the
 *                  installed packs; null where there are none ({@link StructureStarts})
 * @param level     the integrated server's own level for the dimension, which features placed on
 *                  predicted land may be shown behind a guard ({@link PredictionGuard}); null on a server
 * @param draws     the whole choice of each structure set that, on a server, names a structure this
 *                  game doesn't have ({@link ServerRules}); empty otherwise
 */
public record PredictionInputs(long seed, String dimension, NoiseBasedChunkGenerator generator, RandomState randomState,
                               HolderLookup.Provider registries, boolean fromWorld, RegistryAccess access,
                               @Nullable StructureTemplateManager templates, @Nullable ServerLevel level,
                               Map<ResourceKey<StructureSet>, List<StructureDraw>> draws) {
    public PredictionInputs(long seed, String dimension, NoiseBasedChunkGenerator generator, RandomState randomState, HolderLookup.Provider registries,
                            boolean fromWorld, RegistryAccess access, @Nullable StructureTemplateManager templates, @Nullable ServerLevel level) {
        this(seed, dimension, generator, randomState, registries, fromWorld, access, templates, level, Map.of());
    }

    public Holder<NoiseGeneratorSettings> settingsHolder() {
        return generator.generatorSettings();
    }

    public NoiseGeneratorSettings settings() {
        return generator.generatorSettings().value();
    }

    public BiomeSource biomeSource() {
        return generator.getBiomeSource();
    }

    public int seaLevel() {
        return settings().seaLevel();
    }

    /** {@link #draws} as one text, the same for the same choices: part of what predicted structures are made with. */
    public String drawsText() {
        StringBuilder text = new StringBuilder();
        draws.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().identifier().toString())).forEach(entry -> {
            text.append(entry.getKey().identifier()).append('\n');
            for (StructureDraw draw : entry.getValue()) {
                text.append(draw.name()).append(' ').append(draw.weight()).append(' ').append(new TreeSet<>(draw.biomes())).append('\n');
            }
        });
        return text.toString();
    }

    @Override
    public String toString() {
        return "PredictionInputs[" + dimension + ", " + settingsHolder().unwrapKey().map(Object::toString).orElse("inline settings")
            + (fromWorld ? ", the world's own" : ", from this client's data") + "]";
    }
}
