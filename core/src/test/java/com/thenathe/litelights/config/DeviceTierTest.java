package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.DeviceFeatures;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.DeviceLimits;
import com.mojang.renderpearl.api.device.DeviceType;
import com.mojang.renderpearl.api.device.HintsAndWorkarounds;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DeviceTierTest {
    @Test
    @DisplayName("slow devices are recognised by what they report")
    void slowDevicesAreRecognised() {
        assertFalse(DeviceTier.isLowEnd(device(DeviceType.DISCRETE, 16384)));
        assertTrue(DeviceTier.isLowEnd(device(DeviceType.INTEGRATED, 16384)));
        assertTrue(DeviceTier.isLowEnd(device(DeviceType.CPU, 16384)));
        assertTrue(DeviceTier.isLowEnd(device(DeviceType.DISCRETE, 8192)));
    }

    private static DeviceInfo device(DeviceType type, int textureSize) {
        return new DeviceInfo(
                "Intel", "Intel", "", true, "Vulkan", 1f,
                new DeviceLimits(16, 4, textureSize, Long.MAX_VALUE, 0, 0, 0),
                new DeviceFeatures(false, true, true, true, false, true, true, true, true),
                Set.of(),
                new HintsAndWorkarounds(false, false, false, false),
                type
        );
    }
}
