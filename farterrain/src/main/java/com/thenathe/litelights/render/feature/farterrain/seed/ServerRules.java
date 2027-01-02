package com.thenathe.litelights.render.feature.farterrain.seed;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;

/**
 * A server's {@link GenerationRules} put into this game's own copy of the world generation
 * ({@link InstalledGenerationData}), one entry at a time, in place of what the installed packs say.
 * An entry that can't be used is left out alone and named in {@link #leftOut}; the rest still
 * applies. Far land may then be wrong there, until the real chunks replace it.
 *
 * <p>Entries are changed in their own holders, so everything that points at a set or a structure
 * (an exclusion zone, the placement state) sees the change too.
 */
final class ServerRules {
    /** What a game with its own packs alone follows. */
    static final ServerRules NONE = new ServerRules();

    private final Map<ResourceKey<StructureSet>, List<StructureDraw>> draws = new HashMap<>();
    private final Set<String> leftOut = new LinkedHashSet<>();

    private ServerRules() {
    }

    /** Changes the structures and sets of these registries to what the rules say. */
    static ServerRules apply(GenerationRules rules, HolderLookup.Provider registries) {
        ServerRules applied = new ServerRules();
        if (rules.structureBiomes() != null) {
            applied.applyBiomes(rules.structureBiomes(), registries);
        }
        if (rules.structureSets() != null) {
            applied.applySets(rules, registries);
        }
        return applied;
    }

    /** The whole choice of each set that names a structure this game doesn't have. */
    Map<ResourceKey<StructureSet>, List<StructureDraw>> draws() {
        return draws;
    }

    /** What couldn't be used, each with the reason. */
    Set<String> leftOut() {
        return leftOut;
    }

    private void applyBiomes(JsonObject structureBiomes, HolderLookup.Provider registries) {
        HolderLookup.RegistryLookup<Biome> biomes = registries.lookupOrThrow(Registries.BIOME);
        registries.lookupOrThrow(Registries.STRUCTURE).listElements().forEach(holder -> {
            String id = holder.key().identifier().toString();
            JsonElement sent = structureBiomes.get(id);
            if (sent == null) {
                return;
            }
            if (!(sent instanceof JsonArray ids)) {
                leftOut.add("structure " + id + ": its biomes aren't a list");
                return;
            }
            Set<Holder<Biome>> known = new LinkedHashSet<>();
            for (JsonElement biome : ids) {
                Optional<Holder.Reference<Biome>> found = identifier(biome).flatMap(name -> biomes.get(ResourceKey.create(Registries.BIOME, name)));
                if (found.isPresent()) {
                    known.add(found.get());
                } else {
                    leftOut.add("biome " + name(biome) + ": not in this game");
                }
            }
            Structure structure = holder.value();
            // The same biomes stay as they are, so a tag stays a tag and the two sides' fingerprints agree.
            if (!known.equals(new HashSet<>(structure.biomes().stream().toList()))) {
                Structure.StructureSettings settings = structure.settings;
                structure.settings = new Structure.StructureSettings(HolderSet.direct(List.copyOf(known)), settings.spawnOverrides(), settings.step(),
                    settings.terrainAdaptation());
            }
        });
    }

    private void applySets(GenerationRules rules, HolderLookup.Provider registries) {
        DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        HolderLookup.RegistryLookup<Structure> structures = registries.lookupOrThrow(Registries.STRUCTURE);
        registries.lookupOrThrow(Registries.STRUCTURE_SET).listElements().forEach(holder -> {
            String id = holder.key().identifier().toString();
            JsonElement sent = rules.structureSets().get(id);
            StructureSet own = holder.value();
            if (sent == null) {
                if (!rules.unreadable().contains(id)) {
                    holder.value = new StructureSet(List.of(), own.placement());
                }
                return;
            }
            if (!(sent instanceof JsonObject set)) {
                leftOut.add("structure set " + id + ": isn't a structure set");
                return;
            }
            List<StructureDraw> choice = choice(id, set.get("structures"), ops, structures, rules.structureBiomes());
            List<StructureSet.StructureSelectionEntry> here = own.structures();
            if (choice != null) {
                here = choice.stream().filter(draw -> draw.structure() != null)
                    .map(draw -> new StructureSet.StructureSelectionEntry(draw.structure(), draw.weight())).toList();
                if (here.size() < choice.size()) {
                    draws.put(holder.key(), choice);
                }
            }
            holder.value = new StructureSet(here, placement(id, set.get("placement"), ops, own.placement()));
        });
    }

    /** The structures a set may choose, those this game doesn't have included; null when the list can't be read. */
    private @Nullable List<StructureDraw> choice(String set, @Nullable JsonElement sent, DynamicOps<JsonElement> ops,
                                                 HolderLookup.RegistryLookup<Structure> structures, @Nullable JsonObject structureBiomes) {
        if (!(sent instanceof JsonArray entries)) {
            leftOut.add("structure set " + set + ": no list of structures, its own is kept");
            return null;
        }
        List<StructureDraw> choice = new ArrayList<>();
        long total = 0;
        for (JsonElement entry : entries) {
            StructureDraw draw = draw(set, entry, ops, structures, structureBiomes);
            if (draw != null) {
                choice.add(draw);
                total += draw.weight();
            }
        }
        if (total > Integer.MAX_VALUE) {
            leftOut.add("structure set " + set + ": its weights are too large, its own structures are kept");
            return null;
        }
        return choice;
    }

    private @Nullable StructureDraw draw(String set, JsonElement entry, DynamicOps<JsonElement> ops, HolderLookup.RegistryLookup<Structure> structures,
                                         @Nullable JsonObject structureBiomes) {
        Optional<Identifier> named = entry instanceof JsonObject fields ? identifier(fields.get("structure")) : Optional.empty();
        if (named.isPresent() && structures.get(ResourceKey.create(Registries.STRUCTURE, named.get())).isEmpty()) {
            String name = named.get().toString();
            if (entry.getAsJsonObject().get("weight") instanceof JsonPrimitive weight && weight.isNumber() && weight.getAsInt() > 0) {
                leftOut.add("structure " + name + ": not in this game, its places stay empty");
                return new StructureDraw(null, name, weight.getAsInt(), biomesOf(name, structureBiomes));
            }
            leftOut.add("structure set " + set + ": an entry of " + name + " has no usable weight");
            return null;
        }
        DataResult<StructureSet.StructureSelectionEntry> read = read(StructureSet.StructureSelectionEntry.CODEC, ops, entry);
        if (read.result().isEmpty()) {
            leftOut.add("structure set " + set + ": an entry can't be read (" + reason(read) + ")");
            return null;
        }
        return StructureDraw.of(read.result().get());
    }

    private static Set<String> biomesOf(String structure, @Nullable JsonObject structureBiomes) {
        Set<String> ids = new HashSet<>();
        if (structureBiomes != null && structureBiomes.get(structure) instanceof JsonArray sent) {
            sent.forEach(biome -> identifier(biome).ifPresent(id -> ids.add(id.toString())));
        }
        return Set.copyOf(ids);
    }

    /** A set's placement; without its exclusion zone if that is what can't be read, and this game's own if that doesn't help. */
    private StructurePlacement placement(String set, @Nullable JsonElement sent, DynamicOps<JsonElement> ops, StructurePlacement own) {
        if (!(sent instanceof JsonObject fields)) {
            leftOut.add("structure set " + set + ": no placement, its own is kept");
            return own;
        }
        DataResult<StructurePlacement> whole = read(StructurePlacement.CODEC, ops, fields);
        if (whole.result().isPresent()) {
            return whole.result().get();
        }
        if (fields.has("exclusion_zone")) {
            JsonObject without = fields.deepCopy();
            without.remove("exclusion_zone");
            Optional<StructurePlacement> rest = read(StructurePlacement.CODEC, ops, without).result();
            if (rest.isPresent()) {
                leftOut.add("structure set " + set + ": its exclusion zone can't be used (" + reason(whole) + ")");
                return rest.get();
            }
        }
        leftOut.add("structure set " + set + ": its placement can't be read, its own is kept (" + reason(whole) + ")");
        return own;
    }

    /** A value read by its codec; a codec that throws (a mod's may) is one that can't read it. */
    private static <T> DataResult<T> read(Codec<T> codec, DynamicOps<JsonElement> ops, JsonElement value) {
        try {
            return codec.parse(ops, value);
        } catch (RuntimeException failure) {
            return DataResult.error(failure::toString);
        }
    }

    private static String reason(DataResult<?> failed) {
        return failed.error().map(DataResult.Error::message).orElse("unknown");
    }

    private static Optional<Identifier> identifier(@Nullable JsonElement value) {
        return value instanceof JsonPrimitive text && text.isString() ? Optional.ofNullable(Identifier.tryParse(text.getAsString())) : Optional.empty();
    }

    private static String name(JsonElement value) {
        return value instanceof JsonPrimitive text ? text.getAsString() : "without a name";
    }
}
