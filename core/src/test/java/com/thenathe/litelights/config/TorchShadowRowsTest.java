package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.litelights.config.LiteLightsOptions.TorchShadowCulling;
import com.thenathe.litelights.config.LiteLightsOptions.EffectResolution;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The rows that came out of the torch shadow trial: where they are, what a file of a trial jar keeps of its trial
 * rows, and that the two rows that are always on now can't be switched off by a file.
 */
class TorchShadowRowsTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    private UnifiedConfig game;

    @BeforeEach
    void loadOptions() {
        UnifiedConfig.loadOptions(configFolder);
        game = new UnifiedConfig(folder);
    }

    @AfterEach
    void putBack() {
        UnifiedConfig.putBack();
    }

    @Test
    void newPlayersStartWithEveryOptimizationAsHighAsItGoes() {
        game.start();
        assertEquals(EffectResolution.QUARTER, LiteLightsOptions.TORCH_SHADOW_RESOLUTION.get());
        assertEquals(LiteLightsOptions.TorchLightResolution.HALF, LiteLightsOptions.TORCH_LIGHT_RESOLUTION.get());
        assertEquals(LiteLightsOptions.SharedTorchShadows.BLOCKS_5, LiteLightsOptions.SHARE_TORCH_SHADOWS.get());
        assertTrue(LiteLightsOptions.TORCH_SLOWER_TURNS.get());
        assertTrue(LiteLightsOptions.TORCH_MISC_OPTIMIZATIONS.get());
        assertEquals(TorchShadowCulling.LAMPS_32, LiteLightsOptions.TORCH_SHADOW_CULLING.get());
        assertTrue(LiteLightsOptions.MOBS_SHARE_TORCH_RAYS.get());
        assertTrue(LightOptions.FAST_TRACED_TORCHES.get());
        assertEquals(LiteLightsOptions.ShadowEdges.OFF, LiteLightsOptions.TORCH_SHADOW_EDGES.get());
    }

    /** The starts of earlier builds of 2.2.0 were lower, and their files name every row. */
    @Test
    void aFileKeepsTheStepsItNames() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 15, \"options\": {\"shadows.torch_resolution\": \"half\", "
                + "\"lights.torch_light_resolution\": \"full\", \"lights.share_torch_shadows\": \"off\"}}").start();
        assertEquals(EffectResolution.HALF, LiteLightsOptions.TORCH_SHADOW_RESOLUTION.get());
        assertEquals(LiteLightsOptions.TorchLightResolution.FULL, LiteLightsOptions.TORCH_LIGHT_RESOLUTION.get());
        assertEquals(LiteLightsOptions.SharedTorchShadows.OFF, LiteLightsOptions.SHARE_TORCH_SHADOWS.get());
        game.file.save();
        assertEquals("off", game.options().get("lights.share_torch_shadows").getAsString());
    }

    @Test
    void theResolutionsAreRightUnderShadowRefreshAndCullingIsTheLastOfItsGroup() {
        game.start();
        List<String> shadows = rowsOf("shadows");
        int refresh = shadows.indexOf("shadows.refresh");
        assertEquals(List.of("shadows.sun_resolution", "shadows.sun_resolution_by_window", "shadows.torch_resolution"),
                shadows.subList(refresh + 1, refresh + 4));
        List<String> more = rowsOf("fine_tuning");
        assertEquals(List.of("lights.torch_slower_turns", "lights.torch_misc_optimizations", "lights.mobs_share_torch_rays",
                        "lights.torch_light_resolution", "lights.share_torch_shadows", "lights.torch_shadow_culling"),
                more.subList(more.size() - 6, more.size()));
    }

    private static List<String> rowsOf(String section) {
        return SettingsLayout.sections(Pages.SHADOWS, LiteLightsConfig.registry()).stream()
                .filter(found -> found.id().equals(section)).findFirst().orElseThrow()
                .rows().stream().map(row -> row.option().id()).toList();
    }

    @Test
    void halvingsAndLampsAreWhatTheLampsPassIsGiven() {
        assertEquals(0, EffectResolution.FULL.halvings());
        assertEquals(1, EffectResolution.HALF.halvings());
        assertEquals(2, EffectResolution.QUARTER.halvings());
        assertEquals(List.of(8, 16, 32, 64), List.of(TorchShadowCulling.values()).stream().map(TorchShadowCulling::lamps).toList());
    }

    @ParameterizedTest
    @CsvSource({
        // as the trial jars wrote them without the player touching one: nothing is filled in, so the new starts apply
        "'{\"trials.torch.skip_unread\": false, \"trials.torch.strongest\": 0, \"trials.torch.half_size\": false, "
            + "\"trials.torch.plants_keep\": false, \"trials.torch.slower_turns\": false}', '{}'",
        "'{\"trials.torch.half_size\": true}', '{\"shadows.torch_resolution\": \"half\"}'",
        "'{\"trials.torch.slower_turns\": true}', '{\"lights.torch_slower_turns\": true}'",
        "'{\"trials.torch.skip_unread\": true}', '{\"lights.torch_misc_optimizations\": true}'",
        "'{\"trials.torch.plants_keep\": true}', '{\"lights.torch_misc_optimizations\": true}'",
        "'{\"trials.torch.strongest\": 2}', '{\"lights.torch_shadow_culling\": \"lamps_8\"}'",
        "'{\"trials.torch.strongest\": 8}', '{\"lights.torch_shadow_culling\": \"lamps_8\"}'",
        "'{\"trials.torch.strongest\": 10}', '{\"lights.torch_shadow_culling\": \"lamps_16\"}'",
        "'{\"trials.torch.strongest\": 16}', '{\"lights.torch_shadow_culling\": \"lamps_16\"}'",
        "'{\"trials.torch.strongest\": \"many\", \"trials.torch.half_size\": 1}', '{}'",
        // what was chosen in the new rows since is not taken back by a trial row that is still in the file
        "'{\"trials.torch.half_size\": true, \"shadows.torch_resolution\": \"quarter\", \"trials.torch.strongest\": 6, "
            + "\"lights.torch_shadow_culling\": \"lamps_64\", \"trials.torch.slower_turns\": true, \"lights.torch_slower_turns\": false, "
            + "\"trials.torch.plants_keep\": true, \"lights.torch_misc_optimizations\": false}', '{}'"})
    void aTrialRowThatWasSetCarriesOver(String before, String added) {
        JsonObject root = new JsonObject();
        root.add("options", JsonParser.parseString(before));
        ConfigMigrations.gridRays(root);
        JsonObject expected = JsonParser.parseString(before).getAsJsonObject();
        JsonParser.parseString(added).getAsJsonObject().entrySet().forEach(row -> expected.add(row.getKey(), row.getValue()));
        assertEquals(expected, root.getAsJsonObject("options"));
    }

    /** The owner's file of the combined trial jar: every row on but the number of torches. */
    @Test
    void aFileOfATrialJarOpensWithItsRowsAndKeepsTheOldOnes() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"trials.torch.skip_unread\": true, "
                + "\"trials.torch.strongest\": 0, \"trials.torch.half_size\": true, \"trials.torch.plants_keep\": true, "
                + "\"trials.torch.slower_turns\": true, \"shadows.refresh\": \"quarter\"}}").start();
        assertEquals(EffectResolution.HALF, LiteLightsOptions.TORCH_SHADOW_RESOLUTION.get());
        assertTrue(LiteLightsOptions.TORCH_SLOWER_TURNS.get());
        assertTrue(LiteLightsOptions.TORCH_MISC_OPTIMIZATIONS.get());
        assertEquals(TorchShadowCulling.LAMPS_32, LiteLightsOptions.TORCH_SHADOW_CULLING.get());
        assertEquals(LiteLightsOptions.ShadowRefresh.QUARTER, LiteLightsOptions.SHADOW_REFRESH.get());
        game.file.save();
        assertTrue(game.options().get("trials.torch.half_size").getAsBoolean());
        assertEquals(0, game.options().get("trials.torch.strongest").getAsInt());
    }

    /** The step All never differed from 64 and is gone. */
    @Test
    void aFileThatChoseAllHasSixtyFour() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 14, \"options\": {\"lights.torch_shadow_culling\": \"all\"}}").start();
        assertEquals(TorchShadowCulling.LAMPS_64, LiteLightsOptions.TORCH_SHADOW_CULLING.get());
        game.file.save();
        assertEquals("lamps_64", game.options().get("lights.torch_shadow_culling").getAsString());

        // also where a trial row is still in the file, which doesn't take the choice back
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"lights.torch_shadow_culling\": \"all\", "
                + "\"trials.torch.strongest\": 6}}").start();
        assertEquals(TorchShadowCulling.LAMPS_64, LiteLightsOptions.TORCH_SHADOW_CULLING.get());
    }

    /** With the trial's number at 0 every torch sent its ray. Left as it came, the row takes the new start, as the other four do. */
    @Test
    void aTrialFileWithNoNumberOfTorchesTakesTheNewStart() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"trials.torch.strongest\": 0}}").start();
        assertEquals(TorchShadowCulling.LAMPS_32, LiteLightsOptions.TORCH_SHADOW_CULLING.get());
    }

    @Test
    void aNumberOfTorchesFromTheTrialIsKeptAsTheNearestStep() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"trials.torch.strongest\": 6}}").start();
        assertEquals(TorchShadowCulling.LAMPS_8, LiteLightsOptions.TORCH_SHADOW_CULLING.get());
    }

    /** Light everything in one go and Skip hidden light are always on: no row, and a file that says off is not obeyed. */
    @Test
    void theTwoRowsThatAreAlwaysOnAreGoneAndTheirValuesStayInTheFile() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 13, \"options\": {\"lights.together\": false, "
                + "\"lights.skip_hidden\": false}}").start();
        assertNull(LiteLightsConfig.registry().get("lights.together"));
        assertNull(LiteLightsConfig.registry().get("lights.skip_hidden"));
        game.file.save();
        assertFalse(game.options().get("lights.together").getAsBoolean());
        assertFalse(game.options().get("lights.skip_hidden").getAsBoolean());
    }
}
