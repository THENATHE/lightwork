package com.thenathe.litelights.rulesqa;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.jspecify.annotations.Nullable;

/**
 * The server's side of the far terrain checks of a world's structure rules (docs/QA.md, "Structure
 * rules"): it stands in for a mod that edits the registries, names nothing of Lightwork, and tells
 * it only through the object share, as docs/FAR-TERRAIN-API.md shows.
 *
 * <ul>
 *   <li>{@code /rulesqa starts <minX> <minZ> <maxX> <maxZ>}: has the server really start every
 *   structure of a region and writes them, piece by piece, to {@code starts<minX>_<minZ>.json} in its folder.</li>
 *   <li>{@code /rulesqa edit}: another spacing for villages, no shipwrecks, and swamp huts in
 *   forests and on plains; then the signal. With {@code -Dlightwork.rulesqa.editAtStart=true} the
 *   same before the first level exists, without the signal.</li>
 * </ul>
 */
public final class StructureRulesQa implements ModInitializer {
    private static final String SIGNAL = "litelights:generation_rules_changed";
    /** How far a structure may reach from the chunk it starts in. */
    private static final int REACH_CHUNKS = 8;
    private static @Nullable Region region;

    @Override
    public void onInitialize() {
        if (Boolean.getBoolean("lightwork.rulesqa.editAtStart")) {
            ServerLifecycleEvents.SERVER_STARTING.register(StructureRulesQa::edit);
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (region != null && region.goOn()) {
                region.write();
                region = null;
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("rulesqa")
            .then(Commands.literal("starts")
                .then(Commands.argument("minX", IntegerArgument.integer()).then(Commands.argument("minZ", IntegerArgument.integer())
                    .then(Commands.argument("maxX", IntegerArgument.integer()).then(Commands.argument("maxZ", IntegerArgument.integer())
                        .executes(command -> starts(command.getSource(), IntegerArgument.getInteger(command, "minX"),
                            IntegerArgument.getInteger(command, "minZ"), IntegerArgument.getInteger(command, "maxX"),
                            IntegerArgument.getInteger(command, "maxZ"))))))))
            .then(Commands.literal("edit").executes(command -> {
                MinecraftServer server = command.getSource().getServer();
                edit(server);
                tellFarTerrain(server);
                return 1;
            }))));
    }

    /** Tells Lightwork's far terrain, when it is here, that this server's structure rules have changed. */
    @SuppressWarnings("unchecked")
    private static void tellFarTerrain(MinecraftServer server) {
        Object changed = FabricLoader.getInstance().getObjectShare().get(SIGNAL);
        if (changed instanceof Consumer<?> listener) {
            ((Consumer<MinecraftServer>) listener).accept(server);
        }
    }

    private static void edit(MinecraftServer server) {
        HolderLookup.Provider registries = server.registryAccess();
        Holder.Reference<StructureSet> villages = registries.lookupOrThrow(Registries.STRUCTURE_SET).getOrThrow(BuiltinStructureSets.VILLAGES);
        villages.value = new StructureSet(villages.value().structures(), new RandomSpreadStructurePlacement(23, 9, RandomSpreadType.LINEAR, 10387312));
        Holder.Reference<StructureSet> wrecks = registries.lookupOrThrow(Registries.STRUCTURE_SET).getOrThrow(BuiltinStructureSets.SHIPWRECKS);
        wrecks.value = new StructureSet(List.of(), wrecks.value().placement());
        HolderLookup.RegistryLookup<Biome> biomes = registries.lookupOrThrow(Registries.BIOME);
        Structure hut = registries.lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.SWAMP_HUT).value();
        List<Holder<Biome>> more = new ArrayList<>(hut.biomes().stream().toList());
        for (ResourceKey<Biome> biome : List.of(Biomes.FOREST, Biomes.PLAINS, Biomes.BIRCH_FOREST)) {
            more.add(biomes.getOrThrow(biome));
        }
        Structure.StructureSettings settings = hut.settings;
        hut.settings = new Structure.StructureSettings(HolderSet.direct(more), settings.spawnOverrides(), settings.step(), settings.terrainAdaptation());
    }

    private static int starts(CommandSourceStack source, int minX, int minZ, int maxX, int maxZ) {
        region = new Region(source.getServer().overworld(), minX, minZ, maxX, maxZ);
        return 1;
    }

    /** A region being gone through, a little in every tick so that the server keeps answering. */
    private static final class Region {
        private static final long NANOS_A_TICK = 40_000_000L;

        private final ServerLevel level;
        private final int minX;
        private final int minZ;
        private final int maxX;
        private final int maxZ;
        private final JsonArray found = new JsonArray();
        private int chunkX;
        private int chunkZ;

        private Region(ServerLevel level, int minX, int minZ, int maxX, int maxZ) {
            this.level = level;
            this.minX = minX;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxZ = maxZ;
            this.chunkX = (minX >> 4) - REACH_CHUNKS;
            this.chunkZ = (minZ >> 4) - REACH_CHUNKS;
        }

        /** Goes on for a part of a tick; true once the whole region is written down. */
        private boolean goOn() {
            long until = System.nanoTime() + NANOS_A_TICK;
            ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
            while (chunkZ <= (maxZ >> 4) + REACH_CHUNKS) {
                if (System.nanoTime() > until) {
                    return false;
                }
                if (mayStart(state, chunkX, chunkZ)) {
                    ChunkAccess chunk = level.getChunk(chunkX, chunkZ, ChunkStatus.STRUCTURE_STARTS, true);
                    for (StructureStart start : chunk.getAllStarts().values()) {
                        BoundingBox box = start.getBoundingBox();
                        if (box.maxX() >= minX && box.minX() <= maxX && box.maxZ() >= minZ && box.minZ() <= maxZ) {
                            found.add(written(level, start));
                        }
                    }
                }
                if (++chunkX > (maxX >> 4) + REACH_CHUNKS) {
                    chunkX = (minX >> 4) - REACH_CHUNKS;
                    chunkZ++;
                }
            }
            return true;
        }

        private void write() {
            String file = "starts" + minX + "_" + minZ;
            try {
                Path written = Path.of(file + ".json.part");
                Files.writeString(written, found.toString());
                Files.move(written, Path.of(file + ".json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }

    private static boolean mayStart(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            if (!(set.value().placement() instanceof ConcentricRingsStructurePlacement) && set.value().placement().isStructureChunk(state, chunkX, chunkZ)) {
                return true;
            }
        }
        return false;
    }

    private static JsonObject written(ServerLevel level, StructureStart start) {
        JsonObject object = new JsonObject();
        object.addProperty("structure", String.valueOf(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure())));
        object.addProperty("step", start.getStructure().step().getSerializedName());
        object.addProperty("chunk", start.getChunkPos().toString());
        JsonArray pieces = new JsonArray();
        start.getPieces().forEach(piece -> {
            BoundingBox box = piece.getBoundingBox();
            pieces.add(box.minX() + " " + box.minY() + " " + box.minZ() + " " + box.maxX() + " " + box.maxY() + " " + box.maxZ());
        });
        object.add("pieces", pieces);
        return object;
    }
}
