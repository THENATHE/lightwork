package com.thenathe.lightwork.farterrain.seedhelper;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;

/** The one thing another mod touches: a consumer in Fabric's object share, called the way docs/FAR-TERRAIN-API.md shows. */
class RulesSignalTest {
    @Test
    @SuppressWarnings("unchecked")
    void aModReachesTheListenerThroughTheObjectShare() {
        AtomicInteger heard = new AtomicInteger();
        RulesSignal.listen(server -> heard.incrementAndGet());
        Object changed = FabricLoader.getInstance().getObjectShare().get("lightwork:generation_rules_changed");
        assertInstanceOf(Consumer.class, changed);
        ((Consumer<MinecraftServer>) changed).accept(null);
        assertEquals(1, heard.get());
        Object former = FabricLoader.getInstance().getObjectShare().get("litelights:generation_rules_changed");
        ((Consumer<MinecraftServer>) assertInstanceOf(Consumer.class, former, "mods made for 2.2.3 look for this")).accept(null);
        assertEquals(2, heard.get());
    }

    @Test
    @SuppressWarnings("unchecked")
    void itNeverThrowsAtTheCaller() {
        RulesSignal.listen(server -> {
            throw new IllegalStateException("something of Lightwork's own went wrong");
        });
        Object changed = FabricLoader.getInstance().getObjectShare().get(RulesSignal.KEY);
        assertDoesNotThrow(() -> ((Consumer<MinecraftServer>) changed).accept(null));
    }
}
