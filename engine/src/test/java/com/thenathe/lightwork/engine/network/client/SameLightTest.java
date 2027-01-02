package com.thenathe.lightwork.engine.network.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import net.minecraft.world.level.chunk.DataLayer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SameLightTest {
    private static DataLayer filled(int bytes) {
        byte[] light = new byte[DataLayer.SIZE];
        Arrays.fill(light, (byte) bytes);
        return new DataLayer(light);
    }

    @Test
    @DisplayName("light is the same by its levels, however it is kept")
    void comparesLevels() {
        assertTrue(SameLight.isSame(filled(0xff), filled(0xff)));
        assertTrue(SameLight.isSame(new DataLayer(15), filled(0xff)));
        assertTrue(SameLight.isSame(filled(0), new DataLayer()));
        assertTrue(SameLight.isSame(new DataLayer(7), new DataLayer(7)));
    }

    @Test
    @DisplayName("one level that is different is enough")
    void noticesOneLevel() {
        DataLayer present = filled(0xff);
        present.set(15, 15, 15, 14);
        assertFalse(SameLight.isSame(present, filled(0xff)));
        assertFalse(SameLight.isSame(new DataLayer(15), present));
        assertFalse(SameLight.isSame(new DataLayer(3), new DataLayer()));
        assertFalse(SameLight.isSame(null, new DataLayer()));
    }
}
