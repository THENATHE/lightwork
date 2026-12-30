package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.render.gridrays.SpacesOfSection.Overhang;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.SectionPos;

/**
 * What the grid remembers of the shared block spaces in it: which chunk sections have any, and what sticks out of them into
 * the blocks around, which can be another section's. Empty without Joinery. Render thread only.
 */
final class SharedSpacesInGrid {
    private final LongOpenHashSet sections = new LongOpenHashSet();
    /** By the section whose spaces they stick out of. */
    private final Long2ObjectOpenHashMap<List<Overhang>> overhangs = new Long2ObjectOpenHashMap<>();
    /** The same by the section they reach into. */
    private final Long2ObjectOpenHashMap<Long2ObjectLinkedOpenHashMap<List<Overhang>>> reaching = new Long2ObjectOpenHashMap<>();

    boolean isEmpty() {
        return sections.isEmpty();
    }

    boolean has(long section) {
        return sections.contains(section);
    }

    /** A section was built. Returns the other sections that have to be built again, as what reaches into them isn't what it was. */
    LongList update(long section, boolean hasSpaces, List<Overhang> now) {
        boolean isNew = hasSpaces ? sections.add(section) : sections.remove(section);
        LongLinkedOpenHashSet changed = new LongLinkedOpenHashSet();
        if (isNew && hasSpaces) {
            // a fence right outside is drawn by the posts it stands beside, which it didn't know of
            for (int step = -1; step <= 1; step += 2) {
                changed.add(SectionPos.offset(section, step, 0, 0));
                changed.add(SectionPos.offset(section, 0, 0, step));
            }
        }
        List<Overhang> before = now.isEmpty() ? overhangs.remove(section) : overhangs.put(section, now);
        if (before != null) {
            addDifferent(before, now, changed);
        }
        addDifferent(now, before == null ? List.of() : before, changed);
        if (before != null) {
            before.forEach(overhang -> {
                Long2ObjectLinkedOpenHashMap<List<Overhang>> there = reaching.get(overhang.section());
                if (there != null && there.remove(section) != null && there.isEmpty()) {
                    reaching.remove(overhang.section());
                }
            });
        }
        now.forEach(overhang -> reaching.computeIfAbsent(overhang.section(), key -> new Long2ObjectLinkedOpenHashMap<>())
            .computeIfAbsent(section, key -> new ArrayList<>()).add(overhang));
        changed.remove(section);
        return new LongArrayList(changed);
    }

    private static void addDifferent(List<Overhang> these, List<Overhang> others, LongLinkedOpenHashSet sections) {
        these.stream().filter(overhang -> others.stream().noneMatch(overhang::isSameAs)).forEach(overhang -> sections.add(overhang.section()));
    }

    /** What reaches into a section from those around it. */
    List<Overhang> into(long section) {
        List<Overhang> all = new ArrayList<>();
        reaching.getOrDefault(section, new Long2ObjectLinkedOpenHashMap<>()).forEach((source, there) -> {
            if (source != section) {
                all.addAll(there);
            }
        });
        return all;
    }

    /** Whether something of a shared space beside it reaches into a block. */
    boolean reachesInto(int blockX, int blockY, int blockZ) {
        if (reaching.isEmpty()) {
            return false;
        }
        var there = reaching.get(SectionPos.asLong(blockX >> 4, blockY >> 4, blockZ >> 4));
        int block = GridFormat.blockIndex(blockX & 15, blockY & 15, blockZ & 15);
        return there != null && there.values().stream().anyMatch(some -> some.stream().anyMatch(overhang -> overhang.block() == block));
    }

    void clear() {
        sections.clear();
        overhangs.clear();
        reaching.clear();
    }
}
