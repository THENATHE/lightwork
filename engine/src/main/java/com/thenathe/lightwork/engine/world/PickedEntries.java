package com.thenathe.lightwork.engine.world;

import it.unimi.dsi.fastutil.longs.AbstractLong2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;

/** Goes over the entries of a map with certain keys. Keys that aren't in the map are passed over. */
public final class PickedEntries<V> implements ObjectIterator<Long2ObjectMap.Entry<V>> {
    private final Long2ObjectMap<V> map;
    private final LongIterator keys;
    private Long2ObjectMap.@Nullable Entry<V> next;
    private long last;

    public PickedEntries(Long2ObjectMap<V> map, LongSet keys) {
        this.map = map;
        this.keys = keys.iterator();
    }

    @Override
    public boolean hasNext() {
        while (next == null && keys.hasNext()) {
            long key = keys.nextLong();
            V value = map.get(key);
            if (value != null) {
                next = new AbstractLong2ObjectMap.BasicEntry<>(key, value);
            }
        }
        return next != null;
    }

    @Override
    public Long2ObjectMap.Entry<V> next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        Long2ObjectMap.Entry<V> entry = next;
        last = entry.getLongKey();
        next = null;
        return entry;
    }

    /** Has to come before the next {@link #hasNext()}, as in the game's loops. */
    @Override
    public void remove() {
        map.remove(last);
    }
}
