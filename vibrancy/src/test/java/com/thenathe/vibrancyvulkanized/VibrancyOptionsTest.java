package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonParser;
import com.thenathe.vibrancyvulkanized.config.ChoiceSetting;
import com.thenathe.vibrancyvulkanized.config.NumberSetting;
import com.thenathe.vibrancyvulkanized.config.Setting;
import com.thenathe.vibrancyvulkanized.config.SettingCategory;
import com.thenathe.vibrancyvulkanized.config.VibrancyOptions;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VibrancyOptionsTest {
    @Test
    @DisplayName("ids are unique")
    void idsAreUnique() {
        assertEquals(VibrancyOptions.ALL.size(), VibrancyOptions.ALL.stream().map(Setting::getId).collect(Collectors.toSet()).size());
    }

    @Test
    @DisplayName("defaults can be written and read")
    void defaultsCanBeWrittenAndRead() {
        VibrancyOptions.ALL.forEach(VibrancyOptionsTest::checkDefaults);
    }

    private static <T> void checkDefaults(Setting<T> setting) {
        checkValue(setting, setting.getDefault());

        if (setting.getLowEndDefault() != null) {
            checkValue(setting, setting.getLowEndDefault());
        }
    }

    private static <T> void checkValue(Setting<T> setting, T value) {
        assertEquals(value, setting.parse(setting.toJson(value)), setting.getId());

        if (setting instanceof NumberSetting<?>) {
            @SuppressWarnings("unchecked")
            var number = (NumberSetting<Number>) setting;
            assertEquals(value, number.atStep(number.toStep((Number) value)), setting.getId() + " has a default between two steps");
        }
    }

    @Test
    @DisplayName("what the user asked to be off is off")
    void whatTheUserAskedToBeOffIsOff() {
        assertFalse((Boolean) option("rayTracing.enabled").getDefault());
        assertFalse((Boolean) option("fauxPbr.enabled").getDefault());
        assertFalse((Boolean) option("rakingLight.enabled").getDefault());
        assertEquals(VanillaLightMode.UNCHANGED, option("appearance.vanillaLight").getDefault());
        assertEquals(EntityShadowMethod.SHADOW_MAPS, option("rayTracing.entityShadowMethod").getDefault());
        assertEquals(1, option("shadows.rays").getDefault());
    }

    @Test
    @DisplayName("a single ray is smoothed unless it is switched off")
    void raysAreSmoothed() {
        assertEquals(true, option("shadows.smooth_rays").getDefault());
    }

    private static Setting<?> option(String id) {
        var found = VibrancyOptions.ALL.stream().filter(setting -> setting.getId().equals(id)).toList();
        assertEquals(1, found.size(), id);
        return found.getFirst();
    }
}
