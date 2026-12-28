package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.headroom.core.SystemLists;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What had a row until 2.2.0: on without being asked for, and named by the id it had. */
class AlwaysOnTest {
    @TempDir
    static Path configFolder;

    @Test
    void eachIsOnAndHasNoRowOfItsOwn() {
        UnifiedConfig.loadOptions(configFolder);
        for (AlwaysOn part : AlwaysOn.values()) {
            assertTrue(part.isOn(), part.id());
            if (part != AlwaysOn.NATURAL_FOLIAGE) {
                assertNull(LiteLightsConfig.registry().get(part.id()), part.id());
            }
        }
        UnifiedConfig.putBack();
    }

    @Test
    void thePropertyNamesOneOrAWholeGroup() {
        assertTrue(SystemLists.names(Set.of("weather.glass_dust", "sky.x"), AlwaysOn.GLASS_DUST.id()));
        assertFalse(SystemLists.names(Set.of("weather.glass"), AlwaysOn.GLASS_DUST.id()));
        assertTrue(SystemLists.names(Set.of("weather.*"), AlwaysOn.GROUPED_DROPS.id()));
        assertFalse(SystemLists.names(Set.of(), AlwaysOn.GROUPED_DROPS.id()));
    }
}
