package com.thenathe.litelights.api;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class SunLightTest {
    private static final class Shadows implements SunShadows {
        private final ShadowMethod method;
        private @Nullable String unavailable;

        private Shadows(ShadowMethod method) {
            this.method = method;
        }

        @Override
        public ShadowMethod method() {
            return method;
        }

        @Override
        public @Nullable String unavailableReason() {
            return unavailable;
        }

        @Override
        public @Nullable AddedLight addedLight(Placement placement) {
            return null;
        }

        @Override
        public void close() {
        }
    }

    @Test
    void aMethodFallsBackToTheNextSimplerOne() {
        assertNull(SunLight.shadowsFor(ShadowMethod.REALTIME_MAP), "the kept map needs no provider");

        Shadows realtime = new Shadows(ShadowMethod.REALTIME_MAP);
        SunLight.offer(realtime);
        assertSame(realtime, SunLight.shadowsFor(ShadowMethod.REALTIME_MAP));
        assertSame(realtime, SunLight.shadowsFor(ShadowMethod.RAYS), "no rays are offered");
        assertNull(SunLight.shadowsFor(ShadowMethod.CACHED_MAP), "never more than was asked for");

        Shadows rays = new Shadows(ShadowMethod.RAYS);
        SunLight.offer(rays);
        assertSame(rays, SunLight.shadowsFor(ShadowMethod.RAYS));
        assertSame(realtime, SunLight.shadowsFor(ShadowMethod.REALTIME_MAP));

        rays.unavailable = "no such device";
        assertSame(realtime, SunLight.shadowsFor(ShadowMethod.RAYS));
        realtime.unavailable = "no Sodium";
        assertNull(SunLight.shadowsFor(ShadowMethod.RAYS));
    }
}
