package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Surfaces;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Shows the current choice with a down chevron; pressing it opens the screen's popup list. */
public class Dropdown extends PlateButton {
    public static final int CHEVRON_ROOM = 12;

    /** A list of choices, one of which is picked. */
    public interface Model {
        List<Component> choices();

        int value();

        void set(int index);

        /** A dim word after a choice, such as "Experimental"; null for none. */
        default Component tag(int index) {
            return null;
        }

        default boolean isEnabled(int index) {
            return true;
        }
    }

    private final Model model;
    private final PopupList popup;

    public Dropdown(int w, int h, Model model, PopupList popup) {
        super(0, 0, w, h, Component.empty(), () -> { });
        this.model = model;
        this.popup = popup;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (popup.isOpenFor(this)) {
            popup.close();
            return;
        }
        List<PopupList.Option> options = new ArrayList<>();
        List<Component> choices = model.choices();
        for (int i = 0; i < choices.size(); i++) {
            options.add(new PopupList.Option(choices.get(i), model.tag(i), model.isEnabled(i)));
        }
        popup.open(this, options, model.value(), model::set);
    }

    @Override
    public Component getMessage() {
        List<Component> choices = model.choices();
        int value = model.value();
        return value >= 0 && value < choices.size() ? choices.get(value) : Component.empty();
    }

    /** The room these words take beside the chevron. */
    public static int widthFor(Font font, Component words) {
        return font.width(words) + CHEVRON_ROOM + 8;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        boolean hot = lit() || popup.isOpenFor(this);
        Surfaces.plate(graphics, getX(), getY(), width, height, face(hot, false));
        int colour = textColour(hot, false);
        drawLabel(graphics, colour, CHEVRON_ROOM);
        Glyphs.CHEVRON_DOWN.draw(graphics, getX() + width - CHEVRON_ROOM + 1, getY() + (height - Glyphs.CHEVRON_DOWN.height()) / 2, colour);
    }
}
