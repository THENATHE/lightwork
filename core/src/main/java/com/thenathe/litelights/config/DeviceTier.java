package com.thenathe.litelights.config;

import com.mojang.renderpearl.api.device.DeviceInfo;

/** Tells slow devices from others by what they report about their abilities. Names of devices are never looked at. */
public final class DeviceTier {
    private static final int COMMON_TEXTURE_SIZE = 16384;

    private DeviceTier() {
    }

    public static boolean isLowEnd(DeviceInfo device) {
        return device.limits().maxTextureSize() < COMMON_TEXTURE_SIZE || switch (device.type()) {
            case INTEGRATED, VIRTUAL, CPU -> true;
            case DISCRETE, OTHER -> false;
        };
    }
}
