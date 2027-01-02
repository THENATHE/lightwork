package com.thenathe.panelwork.layout;

/**
 * The columns of a setting's row, as offsets from the list's left edge and worked out from the right: a trailing
 * column (a cost badge, or nothing), the reset, the control, and the name in what is left.
 *
 * @param listW     the list's width
 * @param trailingW the width of the column after the reset; 0 for none
 */
public record RowColumns(int listW, int trailingW) {
    public static final int RESET = 16;
    public static final int MIN_CONTROL_W = 70;
    public static final int MAX_CONTROL_W = 140;
    /** The gap a row's name (and the marks after it) keeps before the row's control. */
    public static final int NAME_GAP = 6;
    /** What the changed mark takes after the name. */
    public static final int CHANGED_ROOM = 5;
    private static final int GAP = 4;

    public RowColumns(int listW) {
        this(listW, 0);
    }

    /** The usual width of a slider, a dropdown or a field: two fifths of the list, within limits. */
    public int controlW() {
        return Math.clamp(Math.round(listW * 0.4F), MIN_CONTROL_W, MAX_CONTROL_W);
    }

    public int trailingDx() {
        return listW - trailingW;
    }

    public int resetDx() {
        return trailingW == 0 ? listW - RESET : trailingDx() - GAP - RESET;
    }

    /** Where every control ends: a switch, as the narrowest, is flush with this edge. */
    public int controlEndDx() {
        return resetDx() - GAP;
    }

    /**
     * The width of a control on a row whose name takes {@code nameW}: the usual one, less for a name that would be
     * cut off (never under the least), and more for a choice whose words are too long for it, as far as the name
     * leaves room.
     */
    public int controlWFor(int nameW, int wordsW) {
        int free = controlEndDx() - NAME_GAP - nameW;
        int usual = controlW();
        return free < usual ? Math.max(MIN_CONTROL_W, free) : Math.clamp(wordsW, usual, free);
    }

    /** An action's button: as wide as a control and its reset together, flush with the list's right edge. */
    public int actionDx() {
        return listW - controlW() - GAP - RESET;
    }

    /** The room a name has before a control that starts at this offset. */
    public static int nameRoom(int controlLeftDx) {
        return controlLeftDx - NAME_GAP;
    }

    /**
     * The widths of segment buttons that share {@code total} pixels, two apart: all equal, and the last takes the
     * pixels left over.
     */
    public static int[] segmentWidths(int total, int count) {
        int[] widths = new int[count];
        int each = (total - 2 * (count - 1)) / count;
        int used = 0;
        for (int i = 0; i < count; i++) {
            widths[i] = i == count - 1 ? total - used : each;
            used += each + 2;
        }
        return widths;
    }
}
