package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The settings as core knows them against those the renderer declares, which core only has at run time. */
class OldVibrancySettingTest {
    private static final String DECLARED = "com.thenathe.vibrancyvulkanized.config.VibrancyOptions";
    private static final String SETTING = "com.thenathe.vibrancyvulkanized.config.Setting";

    @Test
    void theRendererDeclaresTheSameDefaults() throws ReflectiveOperationException {
        List<?> declared = (List<?>) Class.forName(DECLARED).getField("ALL").get(null);
        Class<?> type = Class.forName(SETTING);
        for (Object setting : declared) {
            OldVibrancySetting known = OldVibrancySetting.of((String) type.getMethod("getId").invoke(setting));
            Object usual = type.getMethod("getDefault").invoke(setting);
            Object slow = type.getMethod("getLowEndDefault").invoke(setting);
            var toJson = type.getMethod("toJson", Object.class);
            assertEquals(known.usualDefault(), ((JsonElement) toJson.invoke(setting, usual)), known.id());
            assertEquals(known.slowDefault(), ((JsonElement) toJson.invoke(setting, slow == null ? usual : slow)), known.id() + " on slow devices");
        }
    }
}
