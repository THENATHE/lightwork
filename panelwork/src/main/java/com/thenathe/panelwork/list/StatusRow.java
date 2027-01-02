package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.theme.Metrics;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** A fact with no control: a name at the left and its value in words at the right, such as "Roads charted: 12". */
public final class StatusRow extends ListEntry {
    private final Component name;
    private final Supplier<Component> value;
    private BooleanSupplier good = () -> false;
    private Component description;

    public StatusRow(Component name, Supplier<Component> value) {
        this.name = name;
        this.value = value;
    }

    /** Shows the value in the good colour with a tick while this holds. */
    public StatusRow goodWhen(BooleanSupplier good) {
        this.good = good;
        return this;
    }

    public StatusRow description(Component description) {
        this.description = description;
        return this;
    }

    @Override
    public int height(Font font, int listW) {
        return Metrics.ROW_H;
    }

    @Override
    public void draw(Frame frame) {
        Font font = frame.font();
        RowColumns columns = new RowColumns(frame.w());
        boolean isGood = good.getAsBoolean();
        String words = Ink.trim(font, value.get().getString(), columns.controlW());
        int colour = isGood ? frame.palette().good : frame.palette().textDim;
        int textY = frame.top() + (Metrics.ROW_H - 8) / 2;
        int wordsX = frame.x() + frame.w() - font.width(words);
        frame.graphics().text(font, words, wordsX, textY, colour, false);
        if (isGood) {
            Glyphs.CHECK.draw(frame.graphics(), wordsX - 11, frame.top() + (Metrics.ROW_H - 6) / 2, colour);
        }
        String label = Ink.trim(font, name.getString(), wordsX - (isGood ? 11 : 0) - RowColumns.NAME_GAP - frame.x());
        frame.graphics().text(font, label, frame.x(), textY, frame.palette().text, true);
    }

    @Override
    public boolean lightsUp() {
        return true;
    }

    @Override
    public Component name() {
        return name;
    }

    @Override
    public Component description() {
        return description;
    }
}
