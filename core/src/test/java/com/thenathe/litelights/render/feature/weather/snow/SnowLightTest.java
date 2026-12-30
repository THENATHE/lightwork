package com.thenathe.litelights.render.feature.weather.snow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import org.junit.jupiter.api.Test;

/** The light that decides about visual snow, from worlds that can say it and from those that throw (SnowLight). */
class SnowLightTest {
    private static final BlockPos PLACE = new BlockPos(3, 70, -5);

    private int asked;

    /** One of these for each interface, as every kind of world is remembered by its class. */
    private interface Knowing extends BlockAndLightGetter {
    }

    private interface Throwing extends BlockAndLightGetter {
    }

    private interface Failing extends BlockAndLightGetter {
    }

    private static <T extends BlockAndLightGetter> T world(Class<T> kind, IntSupplier light) {
        return kind.cast(Proxy.newProxyInstance(kind.getClassLoader(), new Class<?>[] {kind},
            (proxy, method, args) -> method.getName().equals("getBrightness") ? light.getAsInt() : null));
    }

    private int throwing() {
        asked++;
        throw new UnsupportedOperationException("no light engine");
    }

    @Test
    void aWorldThatKnowsItsLightIsAsked() {
        BlockAndLightGetter world = world(Knowing.class, () -> 11);
        assertEquals(11, SnowLight.at(world, () -> world(Knowing.class, () -> 4), LightLayer.BLOCK, PLACE));
    }

    @Test
    void theLevelAnswersForOneThatThrowsAndThatIsOnlyTriedOnce() {
        BlockAndLightGetter world = world(Throwing.class, this::throwing);
        BlockAndLightGetter level = world(Knowing.class, () -> 7);
        assertEquals(7, SnowLight.at(world, () -> level, LightLayer.BLOCK, PLACE));
        assertEquals(7, SnowLight.at(world, () -> level, LightLayer.SKY, PLACE.above()));
        assertEquals(1, asked);
    }

    @Test
    void withoutALevelItIsDark() {
        BlockAndLightGetter world = world(Failing.class, this::throwing);
        assertEquals(0, SnowLight.at(world, () -> null, LightLayer.BLOCK, PLACE));
    }
}
