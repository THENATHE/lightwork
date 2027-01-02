package com.thenathe.lightwork.engine.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.NoSuchElementException;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PickedEntriesTest {
    @Test
    void goesOverThePickedOnesThatAreThereAndTakesThemOut() {
        Long2ObjectMap<String> map = new Long2ObjectOpenHashMap<>();
        for (long key = 0; key < 100; key++) {
            map.put(key, "value " + key);
        }
        LongOpenHashSet seen = new LongOpenHashSet();
        PickedEntries<String> entries = new PickedEntries<>(map, LongOpenHashSet.of(3, 50, 99, 1000, -7));
        while (entries.hasNext()) {
            Long2ObjectMap.Entry<String> entry = entries.next();
            assertEquals("value " + entry.getLongKey(), entry.getValue());
            seen.add(entry.getLongKey());
            if (entry.getLongKey() != 50) {
                entries.remove();
            }
        }
        assertEquals(Set.of(3L, 50L, 99L), seen);
        assertEquals(98, map.size());
        assertFalse(map.containsKey(3) || map.containsKey(99));
        assertThrows(NoSuchElementException.class, entries::next);
    }

    @Test
    void nothingPickedIsNothingToDo() {
        assertFalse(new PickedEntries<>(new Long2ObjectOpenHashMap<>(), LongOpenHashSet.of(1)).hasNext());
    }
}
