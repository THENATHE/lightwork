package com.thenathe.lightwork.farterrain.seed;

import com.thenathe.lightwork.api.DataFolder;
import com.thenathe.lightwork.api.LightworkMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.ReportedException;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.jspecify.annotations.Nullable;

/**
 * World generation as this client's own data says it, for a server whose generator the client is
 * never sent. It is loaded the way a new world's server loads it, so what the game would load is
 * what is used: vanilla's built-in packs, every mod's data pack (Fabric adds them to any server
 * pack repository, with their resource conditions and {@code pack.mcmeta} overlays), and loose
 * data packs in {@code <game>/lightwork/datapacks/}, which take priority over both. The packs a
 * new world would have on are selected ({@link MinecraftServer#configurePackRepository}), then the
 * world-generation and dimension registries (vanilla's and the mods' own, as a server reads them:
 * {@link #withModRegistries}) are read through {@link RegistryDataLoader}, with the static
 * registries' tags from the same packs, without touching the game's own registries.
 *
 * <p>A bare scan of each jar's {@code data/} folder would miss nested built-in packs and version
 * overlays; going through the game's own pack loading is what the earlier companion project
 * learned to do.
 *
 * <p>The packs stay open for the structure templates that villages and the like are built from, which
 * are read as they are first needed, until the copy is dropped ({@link #drop}) and nothing predicts
 * with it any more ({@link #use}, {@link #done}).
 */
public final class InstalledGenerationData {
    private final RegistryAccess.Frozen generationRegistries;
    private final RegistryAccess.Frozen dimensions;
    private final HolderLookup.Provider lookups;
    /** Every registry above as one registry access, for the game's features (Decorations). */
    private final RegistryAccess.Frozen access;
    private final List<String> packs;
    private final CloseableResourceManager resources;
    /** The installed packs' structure templates; null where they couldn't be set up. */
    private final @Nullable StructureTemplateManager templates;
    private ServerRules rules = ServerRules.NONE;
    private int users;
    private boolean dropped;

    private InstalledGenerationData(RegistryAccess.Frozen generationRegistries, RegistryAccess.Frozen dimensions, HolderLookup.Provider lookups,
                                    RegistryAccess.Frozen access, List<String> packs, CloseableResourceManager resources) {
        this.generationRegistries = generationRegistries;
        this.dimensions = dimensions;
        this.lookups = lookups;
        this.access = access;
        this.packs = packs;
        this.resources = resources;
        this.templates = templates(resources);
    }

    /**
     * The game's own templates over these packs. It wants a world's folder, where a world's saved
     * structures would be; it gets one of its own, which is gone again before anything is read.
     */
    private static @Nullable StructureTemplateManager templates(CloseableResourceManager resources) {
        try {
            Path folder = Files.createTempDirectory("lightwork-structures");
            try (LevelStorageSource.LevelStorageAccess noWorld = LevelStorageSource.createDefault(folder).createAccess("none")) {
                return new StructureTemplateManager(resources, noWorld, DataFixers.getDataFixer(), BuiltInRegistries.BLOCK);
            } finally {
                deleteFolder(folder);
            }
        } catch (IOException | RuntimeException failure) {
            LightworkMod.LOG.warn("Couldn't set up the installed packs' structure templates; villages and the like stay out of predicted land: {}",
                failure.toString());
            return null;
        }
    }

    private static void deleteFolder(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    /** The folder of loose data packs a player puts a server's world-generation packs in. */
    public static Path datapackFolder(Path gameFolder) {
        return DataFolder.in(gameFolder).resolve("datapacks");
    }

    /** Loads from vanilla's packs, every mod's and the loose folder's. Slow (a second or more): never on the client thread. */
    public static InstalledGenerationData load(Path datapackFolder, Executor executor) {
        // Symbolic links in the loose folder are refused, as a server refuses links it wasn't told to allow.
        PackRepository repository = ServerPacksSource.createPackRepository(datapackFolder, new DirectoryValidator(path -> false));
        return load(repository, withModRegistries(RegistryDataLoader.WORLD_REGISTRIES, DynamicRegistries.getWorldRegistries()), executor);
    }

    /** Loads from the packs a repository offers, selected as for a new world, with vanilla's world registries only. */
    public static InstalledGenerationData load(PackRepository repository, Executor executor) {
        return load(repository, RegistryDataLoader.WORLD_REGISTRIES, executor);
    }

    /**
     * Loads from the packs a repository offers, selected as for a new world, reading these world
     * registries. Throws {@link UnreadableData} when the packs' data can't be read.
     */
    public static InstalledGenerationData load(PackRepository repository, List<RegistryDataLoader.RegistryData<?>> worldRegistries, Executor executor) {
        MinecraftServer.configurePackRepository(repository, WorldDataConfiguration.DEFAULT, true, false);
        List<String> selected = List.copyOf(repository.getSelectedIds());
        List<PackResources> opened = repository.openAllSelected();
        CloseableResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, opened);
        try {
            LayeredRegistryAccess<RegistryLayer> layers = RegistryLayer.createRegistryAccess();
            List<Registry.PendingTags<?>> staticTags = TagLoader.loadTagsForExistingRegistries(resources, layers.getLayer(RegistryLayer.STATIC));
            RegistryAccess.Frozen worldContext = layers.getAccessForLoading(RegistryLayer.WORLD);
            List<HolderLookup.RegistryLookup<?>> worldLookups = TagLoader.buildUpdatedLookups(worldContext, staticTags);
            RegistryAccess.Frozen generationRegistries = loaded(RegistryDataLoader.load(resources, worldLookups, worldRegistries, executor));
            List<HolderLookup.RegistryLookup<?>> dimensionLookups = Stream.concat(worldLookups.stream(), generationRegistries.listRegistries()).toList();
            RegistryAccess.Frozen dimensions = loaded(RegistryDataLoader.load(resources, dimensionLookups, RegistryDataLoader.DIMENSION_REGISTRIES, executor));
            HolderLookup.Provider lookups = HolderLookup.Provider.create(Stream.concat(dimensionLookups.stream(), dimensions.listRegistries()));
            RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
                Stream.concat(Stream.concat(worldContext.registries(), generationRegistries.registries()), dimensions.registries())).freeze();
            return new InstalledGenerationData(generationRegistries, dimensions, lookups, access, selected, resources);
        } catch (RuntimeException failure) {
            resources.close();
            throw failure;
        }
    }

    /**
     * Follows a server's structure rules from here on ({@link ServerRules}). Once at most, and before
     * any inputs are made: new rules are put into a copy loaded afresh.
     *
     * @return what of them couldn't be used, each with the reason
     */
    public Set<String> follow(GenerationRules serverRules) {
        rules = ServerRules.apply(serverRules, lookups);
        return rules.leftOut();
    }

    /** A prediction starts with this copy; {@link #done} once its last worker has stopped. */
    public synchronized void use() {
        users++;
    }

    public synchronized void done() {
        users--;
        closeIfUnused();
    }

    /** Nothing starts with this copy any more: the packs are closed as soon as nothing uses them. */
    public synchronized void drop() {
        dropped = true;
        closeIfUnused();
    }

    private void closeIfUnused() {
        if (dropped && users == 0) {
            resources.close();
        }
    }

    /**
     * The world registries a server reads: vanilla's, then every mod's. A server's world loading
     * reads the mods' registries (those registered through Fabric API) beside vanilla's, but
     * {@link RegistryDataLoader#WORLD_REGISTRIES} holds vanilla's alone. Without the mods' own, a
     * mod's world generation that refers to one (Lithostitched's density functions read their
     * noise from its {@code lithostitched:fast_noise_config} registry, which Tectonic's terrain
     * uses) can't be read, and loading fails for every registry at once: what stopped seed
     * generation on servers with terrain mods in 1.1.1 (DECISIONS, seedgen-server-112).
     */
    static List<RegistryDataLoader.RegistryData<?>> withModRegistries(List<RegistryDataLoader.RegistryData<?>> vanilla,
                                                                      List<RegistryDataLoader.RegistryData<?>> all) {
        Map<ResourceKey<?>, RegistryDataLoader.RegistryData<?>> byKey = new LinkedHashMap<>();
        for (RegistryDataLoader.RegistryData<?> data : vanilla) {
            byKey.put(data.key(), data);
        }
        for (RegistryDataLoader.RegistryData<?> data : all) {
            byKey.putIfAbsent(data.key(), data);
        }
        return List.copyOf(byKey.values());
    }

    /** A load's registries, or {@link UnreadableData} naming what couldn't be read. */
    private static RegistryAccess.Frozen loaded(CompletableFuture<RegistryAccess.Frozen> loading) {
        try {
            return loading.join();
        } catch (CompletionException failure) {
            throw failure.getCause() instanceof ReportedException report ? UnreadableData.from(report) : failure;
        }
    }

    /** The data packs selected, in order (vanilla's, the mods', the loose folder's). */
    public List<String> packs() {
        return packs;
    }

    public RegistryAccess.Frozen generationRegistries() {
        return generationRegistries;
    }

    /** Every registry the codecs may need: the static ones with the packs' tags, world generation, dimensions. */
    public HolderLookup.Provider lookups() {
        return lookups;
    }

    /**
     * The dimension's level stem: a data pack's own if one defines it, else the default world
     * preset's (a server's {@code level-type} can't be known on the client, so "normal" is assumed).
     */
    public Optional<LevelStem> stem(String dimension) {
        Identifier id = Identifier.tryParse(dimension);
        if (id == null) {
            return Optional.empty();
        }
        ResourceKey<LevelStem> key = ResourceKey.create(Registries.LEVEL_STEM, id);
        Optional<LevelStem> fromPacks = dimensions.lookup(Registries.LEVEL_STEM).flatMap(stems -> stems.getOptional(key));
        if (fromPacks.isPresent()) {
            return fromPacks;
        }
        Optional<WorldPreset> preset = generationRegistries.lookup(Registries.WORLD_PRESET).flatMap(presets -> presets.getOptional(WorldPresets.NORMAL));
        return preset.flatMap(found -> found.createWorldDimensions().get(key));
    }

    /**
     * The inputs for a dimension and seed, or empty when the dimension isn't made by the game's
     * noise generator here (a flat world, an unknown dimension, a mod's own generator type).
     */
    public Optional<PredictionInputs> inputsFor(String dimension, long seed) {
        return stem(dimension).flatMap(stem -> {
            if (!(stem.generator() instanceof NoiseBasedChunkGenerator noise)) {
                return Optional.empty();
            }
            DimensionType type = stem.type().value();
            RandomState randomState = RandomState.createForGenerator(lookups.lookupOrThrow(Registries.NOISE), seed, noise,
                LevelHeightAccessor.create(type.minY(), type.height()));
            return Optional.of(new PredictionInputs(seed, dimension, noise, randomState, lookups, false, access, templates, null, rules.draws()));
        });
    }
}
