package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.thenathe.litelights.api.LightSettings.SharedShadows;
import com.thenathe.vibrancyvulkanized.config.BooleanSetting;
import com.thenathe.vibrancyvulkanized.config.ChoiceSetting;
import com.thenathe.vibrancyvulkanized.config.FactorSetting;
import com.thenathe.vibrancyvulkanized.config.IntSetting;
import com.thenathe.vibrancyvulkanized.config.Setting;
import com.thenathe.vibrancyvulkanized.config.SettingCategory;
import com.thenathe.vibrancyvulkanized.config.SettingsStore;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SettingsStoreTest {
    enum Shape { ROUND, SQUARE }

    private static final class Fields {
        private boolean enabled = true;
        private int count = 400;
        private float strength = 1f;
        private Shape shape = Shape.ROUND;
    }

    private final Fields fields = new Fields();
    private final BooleanSetting enabled = new BooleanSetting("a.enabled", SettingCategory.GENERAL,
            () -> fields.enabled, value -> fields.enabled = value);
    private final IntSetting count = new IntSetting("a.count", SettingCategory.GENERAL, 25, 1000, 25,
            () -> fields.count, value -> fields.count = value);
    private final FactorSetting strength = new FactorSetting("a.strength", SettingCategory.GENERAL, 0f, 2f,
            () -> fields.strength, value -> fields.strength = value);
    private final ChoiceSetting<Shape> shape = ChoiceSetting.ofEnum("a.shape", SettingCategory.GENERAL, Shape.class,
            () -> fields.shape, value -> fields.shape = value);
    private final FakeLightSettings source = new FakeLightSettings();

    private SettingsStore store() {
        var store = new SettingsStore(source, List.of(enabled, count, strength, shape));
        store.follow();
        return store;
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    @Test
    @DisplayName("without anything chosen everything is at its default and nothing is saved")
    void nothingIsSavedWithoutAChange() {
        store();
        assertEquals(400, fields.count);
        assertEquals(0, source.saves);
        assertEquals(List.of("a.enabled", "a.count", "a.strength", "a.shape"), source.read);
    }

    @Test
    @DisplayName("changes are saved in one go and take effect")
    void changesTakeEffect() {
        var changes = new HashMap<Setting<?>, JsonElement>();
        changes.put(enabled, json("false"));
        changes.put(count, json("100"));
        changes.put(strength, json("0.35"));
        changes.put(shape, json("\"square\""));
        store().update(changes);
        assertEquals(List.of(false, 100, 0.35f, Shape.SQUARE), List.of(fields.enabled, fields.count, fields.strength, fields.shape));
        assertEquals(1, source.saves);
    }

    @Test
    @DisplayName("only what was changed is sent, and a reset takes it back out")
    void onlyChangesAreSent() {
        var store = store();
        store.update(Map.of(count, json("100")));
        assertEquals(Set.of("a.count"), source.chosen.keySet());

        var reset = new HashMap<Setting<?>, JsonElement>();
        reset.put(count, null);
        store.update(reset);
        assertEquals(400, fields.count);
        assertEquals(Set.of(), source.chosen.keySet());
    }

    @Test
    @DisplayName("changes made elsewhere in the settings take effect")
    void changesFromElsewhereTakeEffect() {
        store();
        source.change(Map.of("a.count", json("50")));
        assertEquals(50, fields.count);
    }

    @Test
    @DisplayName("unusable values count as the default")
    void unusableValuesCountAsTheDefault() {
        source.chosen.put("a.count", json("\"many\""));
        source.chosen.put("a.shape", json("\"hexagon\""));
        source.chosen.put("a.strength", json("-3"));
        store();
        assertEquals(400, fields.count);
        assertEquals(Shape.ROUND, fields.shape);
        assertEquals(0f, fields.strength, "a number out of range is limited");
    }

    @Test
    @DisplayName("the default of the device counts")
    void theDefaultOfTheDeviceCounts() {
        source.defaults.put("a.count", json("200"));
        var store = store();
        assertEquals(200, fields.count);
        assertEquals(200, store.defaultOf(count));
    }

    @Test
    @DisplayName("what both renderers share is handed over")
    void sharedValuesAreHandedOver() {
        store();
        source.shared = new SharedShadows(0.6f, 0.2f, 320, 0.4f, false, true);
        source.tellListeners();
        assertEquals(List.of(0.6f, 0.2f, 0.4f),
                List.of(VibrancySettings.shadowDarkness, VibrancySettings.extraShadowDarkness, VibrancySettings.skyLightColour));
        assertEquals(320, VibrancySettings.skyLightShadowDistance);
        assertFalse(VibrancySettings.entityShadowsInSkyLight);
        assertTrue(VibrancySettings.entityShadowsInBlockLight);
    }

    @Test
    @DisplayName("slider steps match values")
    void sliderStepsMatchValues() {
        assertEquals(39, count.getSteps());
        assertEquals(1000, count.atStep(39));
        assertEquals(40, strength.getSteps());

        for (int step = 0; step <= strength.getSteps(); step++) {
            assertEquals(step, strength.toStep(strength.atStep(step)));
        }
    }
}
