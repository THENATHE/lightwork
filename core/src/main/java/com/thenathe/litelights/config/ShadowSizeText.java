package com.thenathe.litelights.config;

import com.thenathe.litelights.render.shadow.ShadowRedrawRules;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The lines under Shadow detail and Custom size: the map size that Automatic comes to, the video memory a size takes, and
 * the size in use when the card couldn't make it.
 */
final class ShadowSizeText {
    private ShadowSizeText() {
    }

    /** Null unless Shadow detail is at Automatic: the others say all there is to know in their names. */
    static @Nullable Component automatic() {
        if (LiteLightsOptions.SHADOW_DETAIL.get() != LiteLightsOptions.ShadowDetail.PIXEL_ACCURATE) {
            return null;
        }
        int reach = ShadowReach.ofMap(OptionValues.LIVE);
        int size = LightingPlan.sunMapSize(OptionValues.LIVE);
        long bytes = ShadowMapSizes.sunMapBytes(size) / 2 * LightingPlan.sunMapTextures(OptionValues.LIVE);
        String memory = Long.toString(bytes >> 20);
        int inUse = ShadowMapSizes.inUse();
        if (inUse > 0 && inUse < size) {
            return Component.translatable("litelights.shadows.automatic.in_use", size, inUse);
        }
        int texelsPerBlock = ShadowMapSizes.texelsPerBlock();
        if (size < ShadowMapSizes.pixelAccurate(reach, texelsPerBlock)) {
            int fitting = (int) (size / (2.0 * ShadowRedrawRules.coverageRadius(reach)));
            return Component.translatable("litelights.shadows.automatic.too_far", size, memory, fitting, texelsPerBlock);
        }
        return Component.translatable("litelights.shadows.automatic.size", size, memory);
    }

    static Component detail() {
        int wanted = LiteLightsOptions.SHADOW_CUSTOM_SIZE.value();
        boolean onlyOne = LightingPlan.sunMapTextures(OptionValues.LIVE) == 1;
        long bytes = ShadowMapSizes.sunMapBytes(wanted);
        String memory = Long.toString((onlyOne ? bytes / 2 : bytes) >> 20);
        int inUse = ShadowMapSizes.inUse();
        boolean custom = LiteLightsOptions.SHADOW_DETAIL.get() == LiteLightsOptions.ShadowDetail.CUSTOM;
        if (custom && inUse > 0 && inUse != wanted) {
            return Component.translatable("litelights.shadows.custom_size.in_use", memory, inUse);
        }
        return Component.translatable(onlyOne ? "litelights.shadows.custom_size.memory_one" : "litelights.shadows.custom_size.memory", memory);
    }
}
