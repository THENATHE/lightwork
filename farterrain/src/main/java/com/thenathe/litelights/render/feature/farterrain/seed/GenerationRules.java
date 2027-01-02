package com.thenathe.litelights.render.feature.farterrain.seed;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jspecify.annotations.Nullable;

/**
 * Where a world's structures go and in which biomes, as the server really has it: every structure
 * set as a data pack would hold it, and every structure's finished list of biomes. The seed helper
 * reads it from the server's registries once every mod has made its edits; the client puts it into
 * its own copy of the world's generation ({@link ServerRules}). docs/FAR-TERRAIN-API.md has the format.
 *
 * <p>Nothing here refuses a format it doesn't know: what is understood is used, and a part that
 * is missing or isn't what it should be is null.
 */
public final class GenerationRules {
    public static final int FORMAT = 1;
    /** Far beyond any real world's rules; a packet that unpacks to more is taken as broken. */
    private static final int MAX_UNPACKED_BYTES = 32 << 20;
    private static final String SETS = "structure_sets";
    private static final String BIOMES = "structure_biomes";
    private static final String UNREADABLE = "unreadable";

    private final @Nullable JsonObject structureSets;
    private final @Nullable JsonObject structureBiomes;
    private final SortedSet<String> unreadable;
    private final String hash;

    private GenerationRules(@Nullable JsonObject structureSets, @Nullable JsonObject structureBiomes, SortedSet<String> unreadable) {
        this.structureSets = structureSets;
        this.structureBiomes = structureBiomes;
        this.unreadable = unreadable;
        this.hash = hashOf(structureSets, structureBiomes);
    }

    /** The rules in these registries. Every structure and set is encoded: never on the client or server thread. */
    public static GenerationRules of(HolderLookup.Provider registries) {
        DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        TreeMap<String, JsonElement> sets = new TreeMap<>();
        TreeMap<String, JsonElement> biomes = new TreeMap<>();
        SortedSet<String> unreadable = new TreeSet<>();
        registries.lookupOrThrow(Registries.STRUCTURE_SET).listElements().forEach(set -> {
            String id = set.key().identifier().toString();
            JsonElement written = GenerationFingerprint.encode(StructureSet.DIRECT_CODEC, ops, set.value());
            if (written == null) {
                unreadable.add(id);
            } else {
                sets.put(id, written);
            }
        });
        registries.lookupOrThrow(Registries.STRUCTURE).listElements().forEach(structure -> {
            String id = structure.key().identifier().toString();
            try {
                JsonArray ids = new JsonArray();
                structure.value().biomes().stream().forEach(biome -> biome.unwrapKey().ifPresent(key -> ids.add(key.identifier().toString())));
                biomes.put(id, ids);
            } catch (RuntimeException unbound) {
                unreadable.add(id);
            }
        });
        return new GenerationRules(object(sets), object(biomes), unreadable);
    }

    private static JsonObject object(Map<String, JsonElement> entries) {
        JsonObject object = new JsonObject();
        entries.forEach(object::add);
        return object;
    }

    private static String hashOf(@Nullable JsonObject sets, @Nullable JsonObject biomes) {
        MessageDigest digest = GenerationFingerprint.sha256();
        GenerationFingerprint.part(digest, SETS);
        GenerationFingerprint.part(digest, sets == null ? "" : GenerationFingerprint.canonical(sets).toString());
        GenerationFingerprint.part(digest, BIOMES);
        GenerationFingerprint.part(digest, biomes == null ? "" : GenerationFingerprint.canonical(biomes).toString());
        return HexFormat.of().formatHex(digest.digest());
    }

    /** The zipped JSON that travels to the client. */
    public byte[] pack() throws IOException {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.addProperty("hash", hash);
        root.add(SETS, structureSets);
        root.add(BIOMES, structureBiomes);
        JsonArray left = new JsonArray();
        unreadable.forEach(left::add);
        root.add(UNREADABLE, left);
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(packed)) {
            zip.write(root.toString().getBytes(StandardCharsets.UTF_8));
        }
        return packed.toByteArray();
    }

    /** Reads what {@link #pack} wrote, or what another version's did. Throws only where there is no JSON object to read at all. */
    public static GenerationRules unpack(byte[] packed) throws IOException {
        byte[] text;
        try (InputStream zip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            text = zip.readNBytes(MAX_UNPACKED_BYTES + 1);
        }
        if (text.length > MAX_UNPACKED_BYTES) {
            throw new IOException("unpacks to more than " + (MAX_UNPACKED_BYTES >> 20) + " MiB");
        }
        JsonObject root;
        try {
            JsonElement read = JsonParser.parseString(new String(text, StandardCharsets.UTF_8));
            if (!read.isJsonObject()) {
                throw new IOException("isn't a JSON object");
            }
            root = read.getAsJsonObject();
        } catch (JsonParseException broken) {
            throw new IOException("isn't JSON", broken);
        }
        SortedSet<String> unreadable = new TreeSet<>();
        if (root.get(UNREADABLE) instanceof JsonArray left) {
            left.forEach(id -> {
                if (id.isJsonPrimitive()) {
                    unreadable.add(id.getAsString());
                }
            });
        }
        return new GenerationRules(root.get(SETS) instanceof JsonObject sets ? sets : null,
            root.get(BIOMES) instanceof JsonObject biomes ? biomes : null, unreadable);
    }

    /** Every structure set by its id, or null when the other side sent none. */
    @Nullable JsonObject structureSets() {
        return structureSets;
    }

    /** Every structure's biome ids by its own id, or null when the other side sent none. */
    @Nullable JsonObject structureBiomes() {
        return structureBiomes;
    }

    /** Sets and structures that are on the server but couldn't be written there. */
    SortedSet<String> unreadable() {
        return unreadable;
    }

    /** The same for the same rules, whoever works it out and in whatever order they came. */
    public String hash() {
        return hash;
    }

    /** How many sets and structures, for the log: never what they are. */
    @Override
    public String toString() {
        return "GenerationRules[" + (structureSets == null ? 0 : structureSets.size()) + " structure sets, "
            + (structureBiomes == null ? 0 : structureBiomes.size()) + " structures, " + unreadable.size() + " unreadable]";
    }
}
