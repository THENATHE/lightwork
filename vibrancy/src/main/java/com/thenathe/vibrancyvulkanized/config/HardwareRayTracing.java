package com.thenathe.vibrancyvulkanized.config;

import com.thenathe.litelights.api.LightSettings.PartState;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** What the settings screen says about hardware ray tracing. */
public final class HardwareRayTracing {
    private HardwareRayTracing() {
    }

    /** Why it can't be used, null if ray tracing works on this device or will after a restart. */
    private static @Nullable Component unavailableReason() {
        String reason = RayTracing.unavailableReason();
        return reason == null || RayTracing.needsRestart() ? null : Component.translatable("config.vibrancy.unavailable.ray_tracing", reason);
    }

    static PartState forShadows() {
        return state("config.vibrancy.rayTracing.enabled.restart");
    }

    /** Mobs can fail alone, and torches keep their rays then. */
    static PartState forMobs() {
        PartState shadows = forShadows();
        return shadows == PartState.READY ? stateAfter(RayTracing.getMobFailure()) : shadows;
    }

    /** So can the sun and moon. */
    static PartState forSun() {
        PartState shadows = forShadows();
        return shadows == PartState.READY ? stateAfter(RayTracing.getSunFailure()) : shadows;
    }

    static PartState forBouncedLight() {
        return state("config.vibrancy.globalIllumination.mode.restart");
    }

    /** {@code restartText} says what it looks like until the game was started again. */
    private static PartState state(String restartText) {
        Component reason = unavailableReason();

        if (reason != null) {
            return new PartState.Unavailable(reason.getString());
        }

        if (RayTracing.needsRestart()) {
            return new PartState.RestartNeeded(restartText);
        }

        return stateAfter(RayTracing.getFailure());
    }

    private static PartState stateAfter(@Nullable String failure) {
        return failure == null ? PartState.READY : new PartState.Failed(
                Component.translatable("config.vibrancy.rayTracing.enabled.failed", failure).getString(), RayTracing::retry);
    }
}
