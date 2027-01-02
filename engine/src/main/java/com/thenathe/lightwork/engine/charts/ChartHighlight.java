package com.thenathe.lightwork.engine.charts;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/** The entry of a chart that is picked. It is known by its name, as entries change places while their times do. */
public final class ChartHighlight {
    private static final int COLOR = 0x60FFFFFF;

    private @Nullable String name;

    public @Nullable String name() {
        return name;
    }

    public void pick(@Nullable String newName) {
        name = newName;
    }

    /** The place of the picked entry, or -1 if there is none or it is gone. */
    int indexIn(List<String> entries) {
        return name == null ? -1 : entries.indexOf(name);
    }

    /** Goes up or down, from one end to the other. The first step picks the first entry, or the last on the way up. */
    void step(List<String> entries, int steps) {
        if (entries.isEmpty()) {
            return;
        }
        int now = indexIn(entries);
        int next = now >= 0 ? now + steps : steps > 0 ? steps - 1 : steps;
        name = entries.get(Math.floorMod(next, entries.size()));
    }

    /** On the entry's slice and behind its line. Called when the pie is drawn and the text isn't yet. */
    void draw(GuiGraphicsExtractor graphics, ChartPlace place) {
        int index = indexIn(place.lines());
        if (index < 0) {
            return;
        }
        ChartPlace.Panel panel = place.panel();
        int top = place.lineTop(index);
        graphics.fill(panel.left() + ChartPlace.LINE_INSET, top, panel.right() - ChartPlace.LINE_INSET, top + ChartPlace.LINE_HEIGHT, COLOR);
        if (index < place.pie().slices().size()) {
            PieElement.add(graphics, place.pieX(), place.pieY(), new Pie(List.of(place.pie().slices().get(index))), List.of(COLOR));
        }
    }
}
