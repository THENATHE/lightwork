package com.thenathe.panelwork.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds room for names on a map, so that they never lie over each other or over a marker. Markers are entered
 * first; then each name asks for a slot under its marker, or over it where something is in the way, and gets none
 * when both are taken. Names that matter most ask first.
 */
public final class LabelSlots {
    /** A place for a name: its top left corner and size. */
    public record Slot(int x, int y, int w, int h) {
        boolean touches(Slot other) {
            return x < other.x + other.w && other.x < x + w && y < other.y + other.h && other.y < y + h;
        }
    }

    public static final int LABEL_H = 10;
    private static final int GAP = 1;

    private final List<Slot> taken = new ArrayList<>();
    private final int left;
    private final int right;

    /** @param left the left edge names stay inside, and {@code right} the right one */
    public LabelSlots(int left, int right) {
        this.left = left;
        this.right = right;
    }

    /** Keeps names off a marker that is {@code size} wide and high around a point. */
    public void marker(int x, int y, int size) {
        taken.add(new Slot(x - size / 2, y - size / 2, size, size));
    }

    /**
     * A slot for a name of this width at a marker: centred under it, else over it.
     *
     * @param reach  how far the marker reaches from its point, up and down
     * @param always takes the slot under the marker even when it isn't free, for the name that has to be read
     * @return the slot, or null when there is no room
     */
    public Slot name(int x, int y, int reach, int w, boolean always) {
        int slotX = Math.max(left, Math.min(x - w / 2, right - w));
        Slot under = new Slot(slotX, y + reach + GAP, w, LABEL_H);
        Slot over = new Slot(slotX, y - reach - GAP - LABEL_H, w, LABEL_H);
        Slot chosen = isFree(under) ? under : isFree(over) ? over : always ? under : null;
        if (chosen != null) {
            taken.add(chosen);
        }
        return chosen;
    }

    private boolean isFree(Slot slot) {
        for (Slot other : taken) {
            if (other.touches(slot)) {
                return false;
            }
        }
        return true;
    }
}
