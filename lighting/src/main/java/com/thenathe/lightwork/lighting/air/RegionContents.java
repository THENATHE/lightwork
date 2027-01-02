package com.thenathe.lightwork.lighting.air;

import java.util.Arrays;
import java.util.BitSet;
import org.jspecify.annotations.Nullable;

/**
 * What the meshes in one of Sodium's regions have in them, and what is different since the ones before. Sections go by their
 * index in the region.
 */
public final class RegionContents {
    private final @Nullable SectionContents[] contents;
    private final SectionChange[] changes;
    /** The ones with anything in their mesh. */
    private final BitSet drawn = new BitSet();
    private final BitSet byPlayer = new BitSet();
    private int casterVersion;

    public RegionContents(int size) {
        contents = new SectionContents[size];
        changes = new SectionChange[size];
        Arrays.fill(changes, SectionChange.NONE);
    }

    /**
     * Another number whenever anything that casts a shadow came, went or changed. Unlike the version of the region's geometry
     * it stays the same if a mesh is only somewhere else in memory, or has other light.
     */
    public int getCasterVersion() {
        return casterVersion;
    }

    void put(int index, SectionContents next) {
        SectionContents before = contents[index];
        SectionChange change = before == null ? SectionChange.EVERYTHING : before.changeTo(next);
        boolean wasDrawn = drawn.get(index);
        contents[index] = next;
        changes[index] = changes[index].and(change);
        drawn.set(index, next.castsShadows());

        if (wasDrawn ? change.changesShadows() : next.castsShadows()) {
            casterVersion++;
        }
    }

    /** What changed since the last call. */
    public SectionChange takeChange(int index) {
        SectionChange change = changes[index];
        changes[index] = SectionChange.NONE;

        // a mesh that was already on its way can come in between, and has nothing new
        if (change.isNone() || !byPlayer.get(index)) {
            return change;
        }

        byPlayer.clear(index);
        return change.byPlayer();
    }

    /** The player did something to a block there, which its next change is most likely from. */
    public void markByPlayer(int index) {
        byPlayer.set(index);
    }

    public void remove(int index) {
        // what was drawn without it has to be drawn again once it is back, even if it is the same as before
        contents[index] = null;
        changes[index] = SectionChange.NONE;
        byPlayer.clear(index);

        if (drawn.get(index)) {
            drawn.clear(index);
            casterVersion++;
        }
    }

    /** When the region goes, with all that is in it. */
    public void clear() {
        for (int index = 0; index < contents.length; index++) {
            remove(index);
        }
    }

    /** Where light comes from in a section, or null if all of its blocks have to be looked at for that. */
    public @Nullable LampPlaces lampsOf(int index) {
        SectionContents section = contents[index];
        LampPlaces lamps = section == null ? null : section.lamps();
        return lamps != null && lamps.isCurrent() ? lamps : null;
    }

    /** Whether light of the sky gets to any face of a section. */
    public boolean isSkylit(int index) {
        SectionContents section = contents[index];
        return section != null && section.isSkylit();
    }
}
