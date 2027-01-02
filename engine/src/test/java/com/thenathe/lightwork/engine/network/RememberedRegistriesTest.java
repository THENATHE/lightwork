package com.thenathe.lightwork.engine.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RememberedRegistriesTest {
    private final RememberedRegistries<Object, String, String> remembered = new RememberedRegistries<>();
    private final Object world = new Object();
    private int made;

    private List<String> join(Object registries, Set<String> packs) {
        Consumer<Consumer<String>> make = packets -> {
            made++;
            packets.accept("registries without " + packs);
            packets.accept("tags " + made);
        };
        return remembered.get(registries, packs, make);
    }

    @Test
    @DisplayName("the second player gets what the first one got, in the same order")
    void reuses() {
        List<String> first = join(world, Set.of("core"));
        assertEquals(List.of("registries without [core]", "tags 1"), first);
        assertEquals(first, join(world, Set.of("core")));
        assertEquals(1, made);
    }

    @Test
    @DisplayName("a player with other data packs, a reload and another world each get their own")
    void makesAnew() {
        join(world, Set.of("core"));
        assertEquals("registries without []", join(world, Set.of()).getFirst());
        assertEquals(2, made);
        remembered.forget();
        assertEquals("tags 3", join(world, Set.of("core")).getLast());
        join(new Object(), Set.of("core"));
        assertEquals(4, made);
        join(world, Set.of("core"));
        assertEquals(5, made);
    }
}
