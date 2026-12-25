package com.thenathe.litelights.gui.widget;

import com.thenathe.litelights.config.RowOutcome;
import com.thenathe.litelights.gui.Glyphs;
import com.thenathe.litelights.gui.RowValue;
import com.thenathe.litelights.gui.ShownValue;
import com.thenathe.litelights.gui.Surfaces;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Shows the current choice with a down chevron; pressing it opens the screen's popup list. */
public final class DropdownWidget extends LiteButton {
    public static final int CHEVRON_ROOM = 12;
    private static final int TICK_ROOM = 11;

    private final RowValue row;
    private final PopupList popup;

    public DropdownWidget(int w, int h, RowValue row, PopupList popup) {
        super(0, 0, w, h, Component.empty(), () -> { });
        this.row = row;
        this.popup = popup;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (popup.isOpenFor(this)) {
            popup.close();
            return;
        }
        List<PopupList.Option> options = new ArrayList<>();
        List<Component> choices = row.choices();
        for (int i = 0; i < choices.size(); i++) {
            options.add(new PopupList.Option(choices.get(i), row.choiceTag(i), row.choiceEnabled(i)));
        }
        popup.open(this, options, row.value(), row::set);
    }

    @Override
    public Component getMessage() {
        return ShownValue.of(row).full();
    }

    /** The room these words take beside the chevron. */
    public static int widthFor(Font font, Component words, boolean hasTick) {
        return font.width(words) + CHEVRON_ROOM + 8 + (hasTick ? TICK_ROOM : 0);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        boolean hot = lit() || popup.isOpenFor(this);
        Surfaces.plate(graphics, getX(), getY(), width, height, face(hot, false));
        int colour = textColour(hot, false);
        ShownValue value = ShownValue.of(row);
        if (value.outcome() == RowOutcome.AS_SET) {
            drawLabel(graphics, colour, CHEVRON_ROOM);
        } else {
            drawOutcome(graphics, value, value.colour(colour));
        }
        Glyphs.CHEVRON_DOWN.draw(graphics, getX() + width - CHEVRON_ROOM + 1, getY() + (height - Glyphs.CHEVRON_DOWN.height()) / 2, colour);
    }

    private void drawOutcome(GuiGraphicsExtractor graphics, ShownValue value, int colour) {
        Font font = Minecraft.getInstance().font;
        int tickRoom = value.hasTick() ? TICK_ROOM : 0;
        int room = width - 8 - CHEVRON_ROOM - tickRoom;
        String text = Ink.trim(font, value.thatFits(font, room).getString(), room);
        int x = getX() + (width - CHEVRON_ROOM - tickRoom - font.width(text)) / 2;
        if (value.hasTick()) {
            Glyphs.CHECK.draw(graphics, x, getY() + (height - Glyphs.CHECK.height()) / 2, colour);
        }
        graphics.text(font, text, x + tickRoom, getY() + (height - 8) / 2, colour, true);
    }
}
