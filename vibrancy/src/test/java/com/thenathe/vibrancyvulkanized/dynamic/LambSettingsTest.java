package com.thenathe.vibrancyvulkanized.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LambSettingsTest {
    private static LambSettings of(String text) {
        return new LambSettings(text.lines().toList());
    }

    @Test
    void whatTheFileDoesNotHaveIsAsTheModStartsOut() {
        LambSettings settings = new LambSettings(List.of());
        assertFalse(settings.isSwitchedOff());
        assertTrue(settings.hasSelf() && settings.hasEntities() && settings.hasGlowing() && settings.areItemsWaterSensitive());
        assertTrue(settings.hasKind("minecraft", "blaze"));
        assertEquals(LambSettings.Fuse.SIMPLE, settings.creeper());
        assertEquals(LambSettings.Fuse.OFF, settings.tnt());
    }

    @Test
    void readsTablesAndSwitches() {
        LambSettings settings = of("""
                # mode = "fancy"
                mode = "off"

                [light_sources]
                \tself = false
                \tentities = true
                \tcreeper = "off"
                \ttnt = "fancy"

                [light_sources.settings.entities.minecraft]
                \tglow_item_frame = false
                """);
        assertTrue(settings.isSwitchedOff());
        assertFalse(settings.hasSelf());
        assertTrue(settings.hasEntities());
        assertEquals(LambSettings.Fuse.OFF, settings.creeper());
        assertEquals(LambSettings.Fuse.FANCY, settings.tnt());
        assertFalse(settings.hasKind("minecraft", "glow_item_frame"));
        assertTrue(settings.hasKind("other", "glow_item_frame"));
    }

    @Test
    void anythingButOffDraws() {
        assertFalse(of("mode = \"fancy\"").isSwitchedOff());
        assertFalse(of("mode = \"fastest\"").isSwitchedOff());
        assertFalse(of("[light_sources]\nmode = \"off\"").isSwitchedOff(), "another table's");
    }
}
