package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.ScreenArea;

/**
 * The elements of one layer of a screen, with a map of where they are. For each new element the game looks through all the
 * others for one it would cover, which takes longer and longer on a full screen. With the map only those close by are
 * looked at, and the answer is the same.
 */
public final class LayerList<E> extends ArrayList<E> {
    private static final Counter SKIPPED = Counter.of("client.fast_gui.searches_skipped");
    private static final Counter SEARCHED = Counter.of("client.fast_gui.searches");
    /** Cells are 32 by 32 units of the screen. */
    private static final int CELL_BITS = 5;
    /** Cells that are far apart share a place in the map, so the screen can be of any size. */
    private static final int PLACES = 256;
    /** With so few elements, looking at all of them is as quick as the map. */
    private static final int FEW = 12;
    /** What takes up more cells than this isn't put on the map but looked at every time, and a search over more looks at everything. */
    private static final int MANY_CELLS = 64;
    /** Left, top, right and bottom. */
    private static final int BOX = 4;

    private int[] boxes = new int[8 * BOX];
    private int boxCount;
    /** Elements that came in, with those that have no place on the screen. */
    private int added;
    private boolean isReplaced;

    /** For each place the last entry of its chain plus one, or 0. Empty as long as there are few elements. */
    private int[] lastEntries = {};
    /** For each entry its box and the entry before it plus one. */
    private int[] entries = {};
    private int entryCount;
    private int[] largeBoxes = {};
    private int largeCount;

    @Override
    public boolean add(E element) {
        take(element);
        return super.add(element);
    }

    @Override
    public void add(int index, E element) {
        take(element);
        super.add(index, element);
    }

    @Override
    public boolean addAll(Collection<? extends E> elements) {
        elements.forEach(this::take);
        return super.addAll(elements);
    }

    @Override
    public boolean addAll(int index, Collection<? extends E> elements) {
        elements.forEach(this::take);
        return super.addAll(index, elements);
    }

    @Override
    public E set(int index, E element) {
        isReplaced = true;
        take(element);
        return super.set(index, element);
    }

    private void take(E element) {
        added++;
        ScreenRectangle bounds = ((ScreenArea) element).bounds();
        if (bounds == null) {
            return;
        }
        int at = boxCount * BOX;
        if (at == boxes.length) {
            boxes = Arrays.copyOf(boxes, at * 2);
        }
        boxes[at] = bounds.left();
        boxes[at + 1] = bounds.top();
        boxes[at + 2] = bounds.right();
        boxes[at + 3] = bounds.bottom();
        boxCount++;
        if (lastEntries.length > 0) {
            putOnMap(boxCount - 1);
        } else if (boxCount > FEW) {
            lastEntries = new int[PLACES];
            for (int box = 0; box < boxCount; box++) {
                putOnMap(box);
            }
        }
    }

    private void putOnMap(int box) {
        int at = box * BOX;
        int left = boxes[at] >> CELL_BITS;
        int top = boxes[at + 1] >> CELL_BITS;
        int right = boxes[at + 2] >> CELL_BITS;
        int bottom = boxes[at + 3] >> CELL_BITS;
        if (isMany(left, top, right, bottom)) {
            if (largeCount == largeBoxes.length) {
                largeBoxes = Arrays.copyOf(largeBoxes, Math.max(8, largeCount * 2));
            }
            largeBoxes[largeCount++] = box;
            return;
        }
        for (int row = top; row <= bottom; row++) {
            for (int column = left; column <= right; column++) {
                if (entryCount * 2 == entries.length) {
                    entries = Arrays.copyOf(entries, Math.max(128, entries.length * 2));
                }
                int place = place(column, row);
                entries[entryCount * 2] = box;
                entries[entryCount * 2 + 1] = lastEntries[place];
                lastEntries[place] = ++entryCount;
            }
        }
    }

    private static boolean isMany(int left, int top, int right, int bottom) {
        return (right - left + 1L) * (bottom - top + 1L) > MANY_CELLS;
    }

    private static int place(int column, int row) {
        return column + row * 37 & PLACES - 1;
    }

    /** Whether one of the elements that came in touches the place, by the game's own rule. */
    boolean reaches(ScreenRectangle bounds) {
        int left = bounds.left();
        int top = bounds.top();
        int right = bounds.right();
        int bottom = bounds.bottom();
        int firstColumn = left >> CELL_BITS;
        int firstRow = top >> CELL_BITS;
        int lastColumn = right >> CELL_BITS;
        int lastRow = bottom >> CELL_BITS;
        if (lastEntries.length == 0 || isMany(firstColumn, firstRow, lastColumn, lastRow)) {
            for (int box = 0; box < boxCount; box++) {
                if (touches(box, left, top, right, bottom)) {
                    return true;
                }
            }
            return false;
        }
        for (int index = 0; index < largeCount; index++) {
            if (touches(largeBoxes[index], left, top, right, bottom)) {
                return true;
            }
        }
        for (int row = firstRow; row <= lastRow; row++) {
            for (int column = firstColumn; column <= lastColumn; column++) {
                for (int entry = lastEntries[place(column, row)]; entry != 0; entry = entries[entry * 2 - 1]) {
                    if (touches(entries[entry * 2 - 2], left, top, right, bottom)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean touches(int box, int left, int top, int right, int bottom) {
        int at = box * BOX;
        return boxes[at] < right && boxes[at + 2] > left && boxes[at + 1] < bottom && boxes[at + 3] > top;
    }

    /** False once something was taken out again, which the map doesn't follow. */
    private boolean hasAll() {
        return !isReplaced && added == size();
    }

    /** In the place of the game's own search. */
    public static boolean isCovered(ScreenRectangle bounds, List<? extends ScreenArea> layer, BooleanSupplier search) {
        if (!(layer instanceof LayerList<?> list) || !ClientRows.FAST_GUI.isActive()) {
            SEARCHED.add();
            return search.getAsBoolean();
        }
        boolean isCovered = list.reaches(bounds);
        if (isCovered && !list.hasAll()) {
            SEARCHED.add();
            return search.getAsBoolean();
        }
        SKIPPED.add();
        return CheckMode.isOn() ? CheckMode.compare(ClientRows.FAST_GUI, "whether a place on the screen is covered", isCovered, search::getAsBoolean) : isCovered;
    }
}
