package com.thenathe.lightwork.lighting.config;

import com.thenathe.lightwork.api.LightSettings.PartState;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** What the settings screen says about hardware ray tracing. */
public final class HardwareRayTracing {
    private HardwareRayTracing() {
    }

    /** Why it can't be used in this session, null if it can. */
    private static @Nullable PartState unavailable() {
        String reason = RayTracing.unavailableReason();
        if (reason == null) {
            return null;
        }
        return switch (RayTracing.startState()) {
            case LEFT_OUT_ONCE -> new PartState.Unavailable("lightwork.lighting.rayTracing.start.left_out");
            case GIVEN_UP -> new PartState.Failed("lightwork.lighting.rayTracing.start.given_up", RayTracing::tryNextStart);
            case ASKED_AGAIN -> new PartState.RestartNeeded("lightwork.lighting.rayTracing.start.asked_again");
            case null, default -> new PartState.Unavailable(Component.translatable("lightwork.lighting.unavailable.ray_tracing", reason).getString());
        };
    }

    static PartState forShadows() {
        PartState unavailable = unavailable();
        return unavailable != null ? unavailable : stateAfter(RayTracing.getFailure());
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
        return forShadows();
    }

    private static PartState stateAfter(@Nullable String failure) {
        return failure == null ? PartState.READY : new PartState.Failed(
                Component.translatable("lightwork.lighting.rayTracing.enabled.failed", failure).getString(), RayTracing::retry);
    }
}
