package com.thenathe.headroom.network.share;

import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.network.NetworkRows;

/** A row whose packets are written once for everyone, with its counters. */
public record Sharing(Optimization row, Counter reused, Counter reusedCompressed) {
    public static final Sharing CHUNKS = of(NetworkRows.SHARED_CHUNKS);
    public static final Sharing ENTITIES = of(NetworkRows.SHARED_ENTITY_PACKETS);

    private static Sharing of(Optimization row) {
        return new Sharing(row, Counter.of(row.id() + ".reused"), Counter.of(row.id() + ".reused_compressed"));
    }
}
