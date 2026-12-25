package com.thenathe.litelights.config;

import net.minecraft.network.chat.Component;

/** The line under the custom shadow size: the video memory it takes, and the size in use when the card couldn't make it. */
final class ShadowSizeText {
    private ShadowSizeText() {
    }

    static Component detail() {
        int wanted = LiteLightsOptions.SHADOW_CUSTOM_SIZE.value();
        boolean onlyOne = LightingPlan.redrawsEveryFrame(OptionValues.LIVE) && !LightingPlan.shadowsGlide(OptionValues.LIVE);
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
