package com.thenathe.litelights.render;

import com.thenathe.litelights.config.BoolOption;
import com.thenathe.litelights.config.EnumOption;
import com.thenathe.litelights.config.FloatOption;
import com.thenathe.litelights.config.IntOption;
import com.thenathe.litelights.config.LiteLightsConfig;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.Option;
import com.thenathe.litelights.config.TestConfigFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The settings of LiteLights 1.3.8 all reach what draws, or are known to be read somewhere else. The rows of far terrain
 * are not here: they belong to its own module.
 */
class RenderSettingsFeedTest {
    private static final Set<String> READ_ELSEWHERE = Set.of(
            // The clouds, which are drawn by a library with settings of its own, and the mist.
            "sky.cloud_clear_patches", "sky.cloud_density", "sky.cloud_density_shared", "sky.cloud_detail", "sky.cloud_height",
            "sky.cloud_largest", "sky.cloud_levels", "sky.cloud_size_variation", "sky.cloud_tall",
            "weather.mist_distance", "weather.mist_layers",
            // What is asked for while something is built or looked up, rather than in every frame.
            "general.natural_foliage", "general.shader_loop_caps", "general.speed_ups.ambient_particle_cache",
            "general.speed_ups.renderer_lookup", "general.speed_ups.still_sound_listener");

    @BeforeAll
    static void loadOptions(@TempDir Path folder) {
        TestConfigFile.useFolder(folder);
        LiteLightsConfig.init();
    }

    @Test
    void everySettingOfLiteLightsChangesTheSnapshotOrIsReadElsewhere() throws IOException {
        // The typed size of the shadow map is only read with this choice.
        LiteLightsOptions.SHADOW_DETAIL.set(LiteLightsOptions.ShadowDetail.CUSTOM);
        Set<String> unread = new TreeSet<>();
        for (String id : oldLiteLightsSettings()) {
            Option<?> option = LiteLightsConfig.registry().get(id);
            if (!reachesTheSnapshot(option)) {
                unread.add(id);
            }
        }
        assertEquals(new TreeSet<>(READ_ELSEWHERE), unread);
    }

    @Test
    void groupingDropsReachesTheSnapshot() {
        assertTrue(reachesTheSnapshot(LiteLightsConfig.registry().get("weather.grouped_drops")));
    }

    private static Set<String> oldLiteLightsSettings() throws IOException {
        try (InputStream table = RenderSettingsFeedTest.class.getResourceAsStream("/config/old-setting-ids.tsv")) {
            return new String(table.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(line -> line.split("\t"))
                    .filter(cells -> cells[0].equals("litelights") && !cells[3].equals("removed"))
                    .map(cells -> cells[2])
                    .filter(id -> !id.startsWith("far_terrain.") && !id.equals("weather.visual_snow.far"))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    private static <T> boolean reachesTheSnapshot(Option<T> option) {
        RenderSettings before = RenderSettingsFeed.build();
        T chosen = option.get();
        try {
            for (T value : otherValues(option)) {
                option.set(value);
                if (!RenderSettingsFeed.build().equals(before)) {
                    return true;
                }
            }
            return false;
        } finally {
            option.set(chosen);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> otherValues(Option<T> option) {
        return (List<T>) switch (option) {
            case BoolOption toggle -> List.of(!toggle.get());
            case EnumOption<?> choice -> choice.choices();
            case IntOption number -> List.of(number.min(), number.max());
            case FloatOption number -> List.of(number.min(), number.max());
            default -> throw new AssertionError(option);
        };
    }
}
