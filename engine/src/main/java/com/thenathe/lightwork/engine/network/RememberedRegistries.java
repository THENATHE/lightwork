package com.thenathe.lightwork.engine.network;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * What a server tells everyone who joins about its registries and tags, kept until either changes. Tags change when data
 * packs are loaded again, and a new world has registries of its own.
 *
 * @param <R> the registries, told apart by identity
 * @param <K> a data pack that both sides have, whose contents are left out
 * @param <P> a packet
 */
public final class RememberedRegistries<R, K, P> {
    private static final Counter MADE = Counter.of("network.registry_cache.made");
    private static final Counter REUSED = Counter.of("network.registry_cache.reused");

    private final Map<Set<K>, List<P>> packets = new HashMap<>();
    private @Nullable R registries;

    /** {@code make} hands over the packets one by one, as the game does. */
    public synchronized List<P> get(R current, Set<K> sharedPacks, Consumer<Consumer<P>> make) {
        if (registries != current) {
            packets.clear();
            registries = current;
        }
        List<P> known = packets.get(sharedPacks);
        if (known == null) {
            MADE.add();
            List<P> made = collect(make);
            packets.put(Set.copyOf(sharedPacks), made);
            return made;
        }
        REUSED.add();
        if (CheckMode.isOn()) {
            return CheckMode.compare(NetworkRows.REGISTRY_CACHE, "the registries for a player who joins", known, () -> collect(make));
        }
        return known;
    }

    private static <P> List<P> collect(Consumer<Consumer<P>> make) {
        List<P> made = new ArrayList<>();
        make.accept(made::add);
        return List.copyOf(made);
    }

    public synchronized void forget() {
        packets.clear();
        registries = null;
    }
}
