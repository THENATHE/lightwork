package com.thenathe.headroom.client;

import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.ScreenArea;

/**
 * The elements of one layer of a screen, with a coarse map of where they are. For each new element the game looks through all
 * the others for one it would cover, which takes longer and longer on a full screen. Most of the time the map can tell that
 * there is none.
 */
public final class LayerList<E> extends ArrayList<E> {
    private static final Counter SKIPPED = Counter.of("client.fast_gui.searches_skipped");
    private static final Counter SEARCHED = Counter.of("client.fast_gui.searches");
    /** Cells are 32 by 32 units of the screen. What lies past the last ones counts as being in them. */
    private static final int CELL_BITS = 5;
    private static final int ROWS = 24;
    private static final int COLUMNS = Integer.SIZE;

    private final int[] taken = new int[ROWS];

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
        take(element);
        return super.set(index, element);
    }

    private void take(E element) {
        ScreenRectangle bounds = ((ScreenArea) element).bounds();
        if (bounds == null) {
            return;
        }
        int columns = columns(bounds);
        int last = cell(bounds.bottom(), ROWS);
        for (int row = cell(bounds.top(), ROWS); row <= last; row++) {
            taken[row] |= columns;
        }
    }

    /** Whether one of the elements may be there. */
    boolean mayReach(ScreenRectangle bounds) {
        int columns = columns(bounds);
        int last = cell(bounds.bottom(), ROWS);
        for (int row = cell(bounds.top(), ROWS); row <= last; row++) {
            if ((taken[row] & columns) != 0) {
                return true;
            }
        }
        return false;
    }

    private static int columns(ScreenRectangle bounds) {
        int first = cell(bounds.left(), COLUMNS);
        int last = cell(bounds.right(), COLUMNS);
        return -1 << first & -1 >>> COLUMNS - 1 - last;
    }

    private static int cell(int position, int count) {
        return Math.clamp(position >> CELL_BITS, 0, count - 1);
    }

    /** For the game's own search, with the answer when it can be spared. */
    public static boolean isFree(ScreenRectangle bounds, List<? extends ScreenArea> layer) {
        if (!(layer instanceof LayerList<?> list) || !ClientRows.FAST_GUI.isActive() || list.mayReach(bounds)) {
            SEARCHED.add();
            return false;
        }
        SKIPPED.add();
        if (CheckMode.isOn()) {
            return CheckMode.compare(ClientRows.FAST_GUI, "whether a place on the screen is free", true, () -> !isCovered(bounds, layer));
        }
        return true;
    }

    private static boolean isCovered(ScreenRectangle bounds, List<? extends ScreenArea> layer) {
        return layer.stream().map(ScreenArea::bounds).anyMatch(other -> other != null && other.intersects(bounds));
    }
}
