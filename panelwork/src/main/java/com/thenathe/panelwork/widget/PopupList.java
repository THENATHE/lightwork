package com.thenathe.panelwork.widget;

import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.layout.PopupPlacement;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The list a dropdown opens. The screen owns one and gives it every click, scroll and key first
 * while it is open ({@link com.thenathe.panelwork.screen.KitScreen} does). It opens under its button, or above when
 * there is more room there, and scrolls when it is taller than the room it has. Disabled options can't be picked.
 */
public class PopupList implements Themed {
    private static final int ROW_H = PopupPlacement.ROW_H;
    private static final int INSET = PopupPlacement.INSET;
    private static final int CHECK_COLUMN = 12;

    /** One row: its label, an optional dim tag after it, and whether it can be picked. */
    public record Option(Component label, Component tag, boolean enabled) {
        public Option(Component label) {
            this(label, null, true);
        }
    }

    private Palette palette = Palette.PANEL;
    private AbstractWidget anchor;
    private List<Option> options = List.of();
    private int chosen;
    private IntConsumer onPick;
    private PopupPlacement place;
    private int scroll;
    private int keyboardRow = -1;

    public PopupList flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    public boolean isOpen() {
        return anchor != null;
    }

    public boolean isOpenFor(AbstractWidget widget) {
        return anchor == widget;
    }

    public void close() {
        anchor = null;
    }

    public void open(AbstractWidget anchor, List<Option> options, int chosen, IntConsumer onPick) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        this.anchor = anchor;
        this.options = options;
        this.chosen = chosen;
        this.onPick = onPick;
        this.keyboardRow = -1;

        int widest = 0;
        for (Option option : options) {
            int tagW = option.tag() == null ? 0 : font.width(option.tag()) + 6;
            widest = Math.max(widest, CHECK_COLUMN + font.width(option.label()) + tagW);
        }
        place = PopupPlacement.of(anchor.getX(), anchor.getY(), anchor.getWidth(), anchor.getHeight(),
                minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight(), options.size(), widest);
        scroll = place.scrollCentredOn(chosen, options.size());
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < place.x() || mouseX >= place.x() + place.w() || mouseY < place.y() + INSET || mouseY >= place.y() + place.h() - INSET) {
            return -1;
        }
        int row = (int) ((mouseY - place.y() - INSET + scroll) / ROW_H);
        return row < options.size() ? row : -1;
    }

    public void extract(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!isOpen()) {
            return;
        }
        int x = place.x();
        int y = place.y();
        int w = place.w();
        int h = place.h();
        graphics.nextStratum();
        Font font = Minecraft.getInstance().font;
        Surfaces.framed(graphics, x, y, w, h, palette.card, palette.accentDeep);
        int hovered = rowAt(mouseX, mouseY);
        int lit = hovered >= 0 ? hovered : keyboardRow;
        graphics.enableScissor(x + 1, y + INSET, x + w - 1, y + h - INSET);
        for (int i = 0; i < options.size(); i++) {
            Option option = options.get(i);
            int rowY = y + INSET + i * ROW_H - scroll;
            boolean isLit = i == lit && option.enabled();
            if (isLit) {
                Surfaces.rounded(graphics, x + 2, rowY, w - 4, ROW_H, palette.accent);
            }
            int colour = !option.enabled() ? palette.textOff : isLit ? palette.accentText : i == chosen ? palette.accent : palette.text;
            int textX = x + INSET + 3;
            int textY = rowY + (ROW_H - 8) / 2;
            if (i == chosen) {
                Glyphs.CHECK.draw(graphics, textX - 1, textY + 1, colour);
            }
            textX += CHECK_COLUMN;
            graphics.text(font, option.label(), textX, textY, colour, !isLit);
            if (option.tag() != null) {
                int tagX = textX + font.width(option.label()) + 6;
                String tag = Ink.trim(font, option.tag().getString(), x + w - INSET - 3 - tagX);
                graphics.text(font, tag, tagX, textY, isLit ? palette.accentText : palette.textDim, false);
                if (i == hovered && !tag.equals(option.tag().getString())) {
                    graphics.setTooltipForNextFrame(font.split(option.tag(), 200), mouseX, mouseY);
                }
            }
        }
        graphics.disableScissor();
    }

    /** For tests: the middle of the option with this label in GUI pixels, or null when it isn't in view. */
    public int[] optionPoint(String label) {
        for (int i = 0; isOpen() && i < options.size(); i++) {
            int middle = place.y() + INSET + i * ROW_H - scroll + ROW_H / 2;
            if (options.get(i).label().getString().equals(label) && rowAt(place.x() + INSET, middle) == i) {
                return new int[] {place.x() + place.w() / 2, middle};
            }
        }
        return null;
    }

    /** True when the popup used the click; a click outside closes it and is used too. */
    public boolean mouseClicked(MouseButtonEvent event) {
        if (!isOpen()) {
            return false;
        }
        int row = rowAt(event.x(), event.y());
        if (row >= 0) {
            if (options.get(row).enabled()) {
                pick(row);
            }
        } else {
            close();
        }
        return true;
    }

    private void pick(int row) {
        IntConsumer callback = onPick;
        close();
        callback.accept(row);
    }

    public boolean mouseScrolled(double vertical) {
        if (!isOpen()) {
            return false;
        }
        scroll = Math.clamp(scroll - (int) Math.round(vertical * ROW_H), 0, place.maxScroll(options.size()));
        return true;
    }

    /** Up, Down, Enter and Escape work in the list; other keys are held back while it is open. */
    public boolean keyPressed(KeyEvent event) {
        if (!isOpen()) {
            return false;
        }
        switch (event.key()) {
            case InputConstants.KEY_ESCAPE -> close();
            case InputConstants.KEY_DOWN -> moveKeyboardRow(1);
            case InputConstants.KEY_UP -> moveKeyboardRow(-1);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> {
                int row = keyboardRow >= 0 ? keyboardRow : chosen;
                if (options.get(row).enabled()) {
                    pick(row);
                }
            }
            default -> {
            }
        }
        return true;
    }

    private void moveKeyboardRow(int step) {
        int from = keyboardRow >= 0 ? keyboardRow : chosen;
        keyboardRow = Math.floorMod(from + step, options.size());
        scroll = place.scrollToShow(keyboardRow, scroll);
    }
}
