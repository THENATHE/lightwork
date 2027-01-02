package com.thenathe.lightwork.engine.culling;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.engine.core.SettingsStore;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Takes over what a player had set in the two mods this package replaces. Their files are only read. */
final class ReplacedMods {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final String LEAVES_FILE = "sodium_leaf_culling.json";
    private static final String DENSITY_FILE = "sodium_density_culling.properties";

    private ReplacedMods() {
    }

    static void importSettings(SettingsStore store, Path configFolder) {
        Path leaves = configFolder.resolve(LEAVES_FILE);
        Path density = configFolder.resolve(DENSITY_FILE);
        try {
            if (Files.isRegularFile(leaves)) {
                store.importOnce(LEAVES_FILE, readLeaves(Files.readString(leaves)));
            }
        } catch (IOException | JsonParseException | IllegalStateException | NullPointerException problem) {
            LOGGER.warn("Couldn't take over the settings in {}: {}", LEAVES_FILE, problem.toString());
        }
        try {
            if (Files.isRegularFile(density)) {
                Properties properties = new Properties();
                try (Reader reader = Files.newBufferedReader(density)) {
                    properties.load(reader);
                }
                store.importOnce(DENSITY_FILE, readDensity(properties));
            }
        } catch (IOException | IllegalArgumentException problem) {
            LOGGER.warn("Couldn't take over the settings in {}: {}", DENSITY_FILE, problem.toString());
        }
    }

    /** Its four modes go by the same names as ours. */
    static Map<String, JsonElement> readLeaves(String json) {
        String quality = JsonParser.parseString(json).getAsJsonObject().get("quality").getAsString();
        return Map.of("culling.leaves.mode", new JsonPrimitive(quality.trim().toLowerCase(Locale.ROOT)));
    }

    /** What is missing or can't be read stays at our default, which is the same as theirs but for the mode. */
    static Map<String, JsonElement> readDensity(Properties properties) {
        Map<String, JsonElement> values = new HashMap<>();
        DensityTiers tiers = DensityTiers.parse(properties.getProperty("tiers", "16:8, 32:4, 64:2"));
        DensityMode mode = findPreset(tiers);
        if (mode == DensityMode.CUSTOM) {
            values.put("culling.density.tiers", new JsonPrimitive(properties.getProperty("tiers").trim()));
        }
        if (properties.getProperty("enabled", "true").trim().equalsIgnoreCase("false")) {
            mode = DensityMode.OFF;
        }
        values.put("culling.density.mode", new JsonPrimitive(mode.name().toLowerCase(Locale.ROOT)));

        for (String key : new String[] {"per_type", "only_living", "keep_named", "debug"}) {
            String value = properties.getProperty(key, "").trim().toLowerCase(Locale.ROOT);
            if (value.equals("true") || value.equals("false")) {
                values.put("culling.density." + key, new JsonPrimitive(Boolean.parseBoolean(value)));
            }
        }
        if (properties.containsKey("excluded_entities")) {
            values.put("culling.density.excluded", new JsonPrimitive(properties.getProperty("excluded_entities").trim()));
        }
        putNumber(values, "culling.density.margin", properties.getProperty("boundary_margin"));
        putNumber(values, "culling.density.update_ticks", properties.getProperty("update_ticks"));
        return values;
    }

    private static DensityMode findPreset(DensityTiers tiers) {
        for (DensityMode preset : new DensityMode[] {DensityMode.LOW, DensityMode.HIGH}) {
            if (preset.tiers("").tiers().equals(tiers.tiers())) {
                return preset;
            }
        }
        return DensityMode.CUSTOM;
    }

    private static void putNumber(Map<String, JsonElement> values, String id, String value) {
        try {
            if (value != null) {
                values.put(id, new JsonPrimitive((int) Math.round(Double.parseDouble(value.trim()))));
            }
        } catch (NumberFormatException notANumber) {
            LOGGER.warn("Couldn't take over {}: {} is not a number", id, value);
        }
    }
}
