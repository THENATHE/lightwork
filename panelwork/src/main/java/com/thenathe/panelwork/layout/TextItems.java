package com.thenathe.panelwork.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * The arithmetic of a list of texts that is edited line by line, as {@link com.thenathe.panelwork.list.ItemRow}
 * rows do it: no entry is blank, none is there twice, and what is typed is kept without the spaces around it.
 * Every method leaves the list it was given alone and returns the list to keep.
 */
public final class TextItems {
    private TextItems() {
    }

    /** The list with the typed text at its end. Blank text, or text that is already in the list, changes nothing. */
    public static List<String> added(List<String> items, String typed) {
        String text = typed.strip();
        if (text.isEmpty() || items.contains(text)) {
            return items;
        }
        List<String> next = new ArrayList<>(items);
        next.add(text);
        return next;
    }

    /**
     * The list with one entry typed over. Emptying an entry takes it out, and so does typing what another entry
     * already says.
     */
    public static List<String> replaced(List<String> items, int index, String typed) {
        String text = typed.strip();
        if (index < 0 || index >= items.size() || text.equals(items.get(index))) {
            return items;
        }
        if (text.isEmpty() || items.contains(text)) {
            return removed(items, index);
        }
        List<String> next = new ArrayList<>(items);
        next.set(index, text);
        return next;
    }

    public static List<String> removed(List<String> items, int index) {
        if (index < 0 || index >= items.size()) {
            return items;
        }
        List<String> next = new ArrayList<>(items);
        next.remove(index);
        return next;
    }

    /** The width of an item's field in a list this wide: all of it but the button's column. */
    public static int fieldW(int listW) {
        return new RowColumns(listW).controlEndDx();
    }
}
