package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.RowStatus;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.StandDown;
import com.thenathe.lightwork.engine.core.StartedRows;
import com.thenathe.lightwork.engine.core.Switch;
import com.thenathe.lightwork.engine.culling.DensityMode;
import com.thenathe.lightwork.engine.culling.LeafMode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientRowsTest {
    /** The mod each row with Automatic leaves its job to. */
    private static final Map<String, List<String>> LEFT_TO = Map.ofEntries(
            Map.entry("blindspot", List.of("client.friends_cache", "client.boat_cache", "client.sidebar_cache", "client.tab_list_cache")),
            Map.entry("polydium", List.of("client.text_cache")),
            Map.entry("immediatelyfast", List.of("client.fast_gui", "client.sign_letters")),
            Map.entry("afterburner", List.of("client.sign_empty_lines", "client.explosion_particles", "client.fast_gui", "client.unfocused_fps",
                    "client.lazy_shaders", "client.late_models", "client.mipmaps", "client.packed_unifont", "client.memory_trim",
                    "client.loading_screen_cap", "client.worker_priority", "client.server_list", "client.gpu_hint", "server.structure_search")),
            Map.entry("modernfix", List.of("client.late_models")),
            Map.entry("asynclocator", List.of("server.structure_search")),
            Map.entry("bellows", List.of("server.selective_data")),
            Map.entry("moonrise", List.of("network.shared_chunks", "world.plain_random", "world.fast_tracking")),
            Map.entry("c2me", List.of("network.chunk_order", "world.quiet_tickets", "world.region_deflate")),
            Map.entry("lithium", List.of("world.blast_blocks", "client.ambient_particle_cache")),
            Map.entry("badoptimizations", List.of("client.renderer_lookup")),
            Map.entry("structure_layout_optimizer", List.of("world.structures")));
    /** Rows that start off, have no Automatic or have modes of their own, with what a player would pick to have them work. */
    private static final Map<String, List<String>> LEFT_TO_WHEN_PICKED = Map.ofEntries(
            Map.entry("client.light_budget", List.of("scalablelux")),
            Map.entry("network.light_same_skip", List.of("scalablelux")),
            Map.entry("world.eager_save_cap", List.of("c2me")),
            Map.entry("terrain.long_distance", List.of("c2me")),
            Map.entry("client.idle_shader_compiler", List.of("afterburner")),
            Map.entry("client.texture_cap", List.of("afterburner")),
            Map.entry("client.fast_filtering", List.of("afterburner")),
            Map.entry("client.gpu_idle_memory", List.of("afterburner")),
            Map.entry("profiler.lighter_charts", List.of("betterf3")),
            Map.entry("culling.leaves.mode", List.of("sodium_leaf_culling", "afterburner")),
            Map.entry("culling.density.mode", List.of("sodium_density_culling")));
    /**
     * Mods whose own settings say whether they do the job: the row, a file in which they do, and one in which they don't.
     * {@link #LEFT_TO} has what they do without a file.
     */
    private record BySetting(String mod, String id, String file, String does, String doesNot) {
    }

    private static final List<BySetting> LEFT_BY_SETTING = List.of(
            new BySetting("moreculling", "culling.leaves.mode", "moreculling.toml", "leavesCullingMode = \"DEPTH\"", "leavesCullingMode = \"DEFAULT\""),
            new BySetting("immediatelyfast", "client.fast_gui", "immediatelyfast.json", "{\"fast_gui_layer_lookup\": true}", "{\"fast_gui_layer_lookup\": false}"),
            new BySetting("immediatelyfast", "client.sign_letters", "immediatelyfast.json", "{\"skip_text_translucency_sorting\": true}",
                    "{\"skip_text_translucency_sorting\": false}"),
            new BySetting("immediatelyfast", "client.sign_outlines", "immediatelyfast.json", "{\"experimental_sign_text_buffering\": true}",
                    "{\"experimental_sign_text_buffering\": false}"));
    /** Rows that have nothing to do beside a mod, whatever the player picks. */
    private static final Map<String, List<String>> ALWAYS_LEFT_TO = Map.of("krypton", List.of("network.compression"));
    /** Rows that can't work beside a mod, whatever the player picks. */
    private static final Map<String, List<String>> UNAVAILABLE_BESIDE = Map.of(
            "crankshaft", List.of("entities.shared_geometry", "entities.animation_throttle", "entities.instancing", "entities.block_entity_instancing",
                    "entities.texture_atlas"),
            "polymer-core", List.of("network.registry_cache", "network.chunk_link", "network.chunk_cache", "network.shared_entity_packets", "network.shared_chunks"),
            "antixray", List.of("network.chunk_link", "network.chunk_cache", "network.shared_chunks"),
            "moonrise", List.of("terrain.long_distance", "world.quiet_tickets", "world.eager_save_cap", "world.region_repair"),
            "almanac", List.of("network.chunk_cache"));

    @Test
    @DisplayName("a row leaves its job to the mod that does it, until the player says On")
    @SuppressWarnings("unchecked")
    void givesWay(@TempDir Path folder) {
        LEFT_TO.forEach((mod, ids) -> {
            EngineCore alone = StartedRows.withMods(folder);
            ids.forEach(id -> assertTrue(alone.row(id).isActive(), id + " is off without " + mod));
            EngineCore beside = StartedRows.withMods(folder, mod);
            for (String id : ids) {
                Optimization row = beside.row(id);
                assertTrue(row.status() instanceof RowStatus.HandledBy, id + " beside " + mod + ": " + row.status().describe());
                ((Setting<Switch>) row.setting()).set(Switch.ON);
                // without patches there is nothing to restart for
                assertTrue(row.isActive() || row.status().equals(new RowStatus.WaitingForRestart(true)), id + ": " + row.status().describe());
                ((Setting<Switch>) row.setting()).set(Switch.AUTOMATIC);
            }
        });
    }

    @Test
    @DisplayName("what starts off is left to the other mod as well, once it isn't off any more")
    @SuppressWarnings("unchecked")
    void givesWayWhenPicked(@TempDir Path folder) {
        LEFT_TO_WHEN_PICKED.forEach((id, others) -> others.forEach(mod -> {
            Setting<Object> setting = (Setting<Object>) StartedRows.withMods(folder, "sodium", mod).row(id).setting();
            Object picked = switch (id) {
                case "culling.leaves.mode" -> LeafMode.SOLID;
                case "culling.density.mode" -> DensityMode.LOW;
                case "terrain.long_distance", "client.fast_filtering", "client.gpu_idle_memory", "profiler.lighter_charts" -> Switch.ON;
                default -> Switch.AUTOMATIC;
            };
            setting.set(picked);
            RowStatus status = StartedRows.withMods(folder, "sodium", mod).row(id).status();
            setting.reset();
            assertTrue(status instanceof RowStatus.HandledBy, id + " beside " + mod + ": " + status.describe());
        }));
    }

    @Test
    @DisplayName("a row goes on beside a mod whose own version of it is switched off")
    void givesWayBySetting(@TempDir Path folder) throws IOException {
        for (BySetting rule : LEFT_BY_SETTING) {
            Files.writeString(folder.resolve(rule.file), rule.does);
            RowStatus status = StartedRows.withMods(folder, "sodium", rule.mod).row(rule.id).status();
            assertTrue(status instanceof RowStatus.HandledBy, rule + ": " + status.describe());
            Files.writeString(folder.resolve(rule.file), rule.doesNot);
            assertTrue(StartedRows.withMods(folder, "sodium", rule.mod).row(rule.id).isActive(), rule.toString());
            Files.delete(folder.resolve(rule.file));
        }
    }

    @Test
    @DisplayName("beside ImmediatelyFast, More Culling and Krypton as they come, only what they do is left to them")
    void besideTheThreeAsTheyCome(@TempDir Path folder) {
        List<String> left = StartedRows.withMods(folder, "sodium", "immediatelyfast", "moreculling", "krypton").rows().stream()
                .filter(row -> row.status() instanceof RowStatus.HandledBy).map(Optimization::id).sorted().toList();
        assertEquals(List.of("client.fast_gui", "client.sign_letters", "network.compression"), left);
    }

    @Test
    @DisplayName("a row that would do nothing beside a mod says so, also with On")
    @SuppressWarnings("unchecked")
    void staysLeftToTheOther(@TempDir Path folder) {
        ALWAYS_LEFT_TO.forEach((mod, ids) -> {
            EngineCore beside = StartedRows.withMods(folder, mod);
            for (String id : ids) {
                Optimization row = beside.row(id);
                ((Setting<Switch>) row.setting()).set(Switch.ON);
                assertFalse(row.isActive(), id + " beside " + mod);
                assertTrue(row.status() instanceof RowStatus.HandledBy, id + " beside " + mod + ": " + row.status().describe());
                row.setting().reset();
            }
        });
    }

    @Test
    @DisplayName("a row that clashes with a mod is unavailable beside it, also with On, and says why")
    @SuppressWarnings("unchecked")
    void staysOffBesideAClash(@TempDir Path folder) {
        UNAVAILABLE_BESIDE.forEach((mod, ids) -> {
            EngineCore beside = StartedRows.withMods(folder, mod);
            for (String id : ids) {
                Optimization row = beside.row(id);
                Setting<Switch> setting = (Setting<Switch>) row.setting();
                setting.set(Switch.ON);
                assertFalse(row.isActive(), id + " beside " + mod);
                assertTrue(row.status() instanceof RowStatus.Unavailable, id + " beside " + mod + ": " + row.status().describe());
                setting.reset();
            }
        });
    }

    @Test
    @DisplayName("every mod a row gives way to is in the tests above")
    void allAreTested(@TempDir Path folder) {
        Set<String> tested = new TreeSet<>();
        LEFT_TO.forEach((mod, ids) -> ids.forEach(id -> tested.add(id + " " + mod)));
        LEFT_TO_WHEN_PICKED.forEach((id, others) -> others.forEach(mod -> tested.add(id + " " + mod)));
        LEFT_BY_SETTING.forEach(rule -> tested.add(rule.id + " " + rule.mod));
        ALWAYS_LEFT_TO.forEach((mod, ids) -> ids.forEach(id -> tested.add(id + " " + mod)));
        UNAVAILABLE_BESIDE.forEach((mod, ids) -> ids.forEach(id -> tested.add(id + " " + mod)));
        Set<String> declared = new TreeSet<>();
        for (Optimization row : StartedRows.withMods(folder).rows()) {
            row.standDowns().forEach(rule -> declared.add(row.id() + " " + rule.modId()));
        }
        assertEquals(declared, tested);
    }

    @Test
    @DisplayName("every mod a row gives way to is named in fabric.mod.json, but for Almanac")
    void allAreInTheMetadata(@TempDir Path folder) throws IOException {
        JsonObject metadata = JsonParser.parseString(Files.readString(Path.of("../core/src/main/resources/fabric.mod.json"))).getAsJsonObject();
        for (Optimization row : StartedRows.withMods(folder).rows()) {
            for (StandDown rule : row.standDowns()) {
                // Lightwork gives way to Almanac without suggesting it to anyone.
                if (rule.modId().equals("almanac")) {
                    continue;
                }
                assertTrue(Stream.of("breaks", "conflicts", "suggests").anyMatch(list -> metadata.getAsJsonObject(list).has(rule.modId())),
                        row.id() + " gives way to " + rule.modId());
            }
        }
    }

    @Test
    @DisplayName("what changes the picture or still needs a measurement starts off")
    void defaults(@TempDir Path folder) {
        EngineCore core = StartedRows.withMods(folder);
        for (String id : List.of("client.explosion_sound_cap", "client.fast_filtering", "client.light_budget", "client.half_outline", "client.lowres_blur", "client.menu_freeze",
                "client.single_clear", "client.sprite_pixels_freed", "client.texture_cap")) {
            assertFalse(core.row(id).isActive(), id);
        }
        for (String id : List.of("entities.tiny_layers", "entities.instancing", "entities.block_entity_instancing", "entities.texture_atlas", "client.explosion_particles", "client.unfocused_fps", "client.lazy_shaders", "client.late_models", "client.mipmaps",
                "client.packed_unifont", "client.memory_trim", "client.loading_screen_cap", "client.worker_priority", "client.server_list",
                "client.gpu_hint", "client.gpu_idle_memory", "client.early_shaders", "client.still_sound_listener", "client.clouds_in_view")) {
            assertTrue(core.row(id).isActive(), id);
        }
    }

    @Test
    @DisplayName("mobs of a kind are drawn together, but not for somebody who had chosen Off while that was the default")
    void mobsOfAKindKeepAChoice(@TempDir Path folder) throws IOException {
        List<String> rows = List.of("entities.instancing", "entities.block_entity_instancing", "entities.texture_atlas");
        Path file = folder.resolve("lightwork.json");

        Files.writeString(file, "{\"schema\": 16, \"engine\": {\"settings\": {\"client.half_outline\": \"on\"}}}");
        EngineCore untouched = StartedRows.withMods(folder);
        rows.forEach(id -> assertTrue(untouched.row(id).isActive(), id + " without a choice"));
        untouched.store().save();
        assertFalse(Files.readString(file).contains("entities.instancing"), "a default is not saved as a choice");

        for (String chosen : List.of("off", "on")) {
            Files.writeString(file, "{\"schema\": 16, \"engine\": {\"settings\": {\"entities.instancing\": \"" + chosen + "\"}}}");
            EngineCore core = StartedRows.withMods(folder);
            rows.forEach(id -> assertEquals(chosen.equals("on"), core.row(id).isActive(), id + " with " + chosen));
            core.store().save();
            JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("engine").getAsJsonObject("settings");
            assertEquals(chosen, saved.get("entities.instancing").getAsString());
        }
    }

    @Test
    @DisplayName("what is always on can still be turned off by its id")
    void alwaysOnHasAWayOut(@TempDir Path folder) {
        List<Optimization> alwaysOn = StartedRows.withMods(folder).rows().stream().filter(Optimization::isAlwaysOn).toList();
        assertEquals(18, alwaysOn.size());
        for (Optimization row : alwaysOn) {
            assertTrue(row.isActive(), row.id());
            assertFalse(StartedRows.withSwitchedOff(folder, row.id()).row(row.id()).isActive(), row.id());
        }
    }
}
