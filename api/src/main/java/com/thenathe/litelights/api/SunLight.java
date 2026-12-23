package com.thenathe.litelights.api;

import java.util.EnumMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Who can give the sun and moon their shadows. The lighting mode names a {@link ShadowMethod}, and
 * {@link #shadowsFor} finds the provider for it or for the nearest simpler method. The kept sun map is the last
 * resort and needs no provider: core draws it itself.
 */
public final class SunLight {
    private static final Map<ShadowMethod, SunShadows> PROVIDERS = new EnumMap<>(ShadowMethod.class);

    private SunLight() {
    }

    /** Offers a provider for its method, in place of the one that was there. */
    public static void offer(SunShadows shadows) {
        PROVIDERS.put(shadows.method(), shadows);
    }

    /** The provider to use when {@code wanted} was chosen, or null for the kept map alone. */
    public static @Nullable SunShadows shadowsFor(ShadowMethod wanted) {
        // from the most demanding method down, which is the order they are declared in the other way round
        for (int i = wanted.ordinal(); i > ShadowMethod.CACHED_MAP.ordinal(); i--) {
            SunShadows shadows = PROVIDERS.get(ShadowMethod.values()[i]);

            if (shadows != null && shadows.unavailableReason() == null) {
                return shadows;
            }
        }

        return null;
    }
}
