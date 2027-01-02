package com.thenathe.panelwork.field;

import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.list.ListEntry;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.widget.FoldStrip;
import com.thenathe.panelwork.widget.IconButton;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A place in a list of places: its icon, its name, and a smaller line under it such as how far it is or why it
 * can't be reached. The whole row is one button: a click, or Enter while it has the focus, picks the place.
 *
 * <pre>{@code
 * list.add(new PlaceRow(PlaceIcon.HARBOUR, Component.literal("Saltmarsh"), () -> Component.literal("412 blocks"), () -> travelTo(place)));
 * }</pre>
 *
 * A row for something that is no place, such as a mark or a stored map, takes any picture instead of a place icon,
 * and {@link #secondary} gives it something to do on a right click.
 */
public final class PlaceRow extends ListEntry {
    private static final int H = 24;

    /** The strip that takes the row's clicks, the right button's too when the row has something for it. */
    private final class Strip extends FoldStrip {
        Strip(Component name, Runnable pick) {
            super(0, H - 1, name, pick);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (secondary != null && event.button() == InputConstants.MOUSE_BUTTON_RIGHT && active && visible && isMouseOver(event.x(), event.y())) {
                secondary.run();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }
    }

    private final IconButton.Picture picture;
    private final Component name;
    private final Supplier<Component> detail;
    private final FoldStrip button;
    private BooleanSupplier reachable = () -> true;
    private BooleanSupplier chosen = () -> false;
    private ToIntFunction<Palette> detailColour = palette -> palette.textDim;
    private Runnable secondary;
    private boolean hasChevron = true;
    private Component description;

    public PlaceRow(PlaceIcon icon, Component name, Supplier<Component> detail, Runnable pick) {
        this(icon::draw, name, detail, pick);
    }

    /**
     * A row with a picture of the caller's own, drawn 16 by 16.
     *
     * @param picture what stands where a place's icon would
     */
    public PlaceRow(IconButton.Picture picture, Component name, Supplier<Component> detail, Runnable pick) {
        this.picture = picture;
        this.name = name;
        this.detail = detail;
        this.button = new Strip(name, pick);
    }

    /** Fades the row and takes its click away while this doesn't hold. The detail line should say why. */
    public PlaceRow reachableWhen(BooleanSupplier reachable) {
        this.reachable = reachable;
        return this;
    }

    /** Marks the row as the place picked: an amber wash and bar, as the open tab has. */
    public PlaceRow chosenWhen(BooleanSupplier chosen) {
        this.chosen = chosen;
        return this;
    }

    public PlaceRow description(Component description) {
        this.description = description;
        return this;
    }

    /** What a click with the right button does, such as opening the place to change it. Nothing unless set. */
    public PlaceRow secondary(Runnable secondary) {
        this.secondary = secondary;
        return this;
    }

    /** The colour of the smaller line, from the palette: {@code palette -> palette.good} for "Open", say. */
    public PlaceRow detailColour(ToIntFunction<Palette> colour) {
        this.detailColour = colour;
        return this;
    }

    /** Leaves the chevron at the right away, for a row whose click doesn't lead anywhere. */
    public PlaceRow withoutChevron() {
        this.hasChevron = false;
        return this;
    }

    /** The small line under the name as it reads now; null when there is none. */
    public Component detail() {
        return detail.get();
    }

    /** Whether the row is lit: the pointer is on it, or it has the keyboard's focus. */
    public boolean isLit() {
        return button.lit();
    }

    @Override
    public int height(Font font, int listW) {
        return H;
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        button.setX(x - 3);
        button.setY(top);
        button.setWidth(listW + 6);
        button.active = reachable.getAsBoolean();
    }

    @Override
    public void draw(Frame frame) {
        Font font = frame.font();
        boolean usable = reachable.getAsBoolean();
        boolean lit = usable && button.lit();
        if (chosen.getAsBoolean()) {
            frame.graphics().fill(frame.x() - 3, frame.top(), frame.x() + frame.w() + 3, frame.top() + H - 1, frame.palette().accentWash);
            frame.graphics().fill(frame.x() - 3, frame.top(), frame.x() - 1, frame.top() + H - 1, frame.palette().accent);
        } else if (lit && !frame.hovered()) {
            // the keyboard's focus lights the row as the pointer does
            frame.graphics().fill(frame.x() - 3, frame.top(), frame.x() + frame.w() + 3, frame.top() + H - 1, frame.palette().hover);
        }
        picture.draw(frame.graphics(), frame.x() + 2, frame.top() + 3, PlaceIcon.SIZE);
        if (!usable) {
            // A veil of the card's own colour fades whatever the picture is.
            frame.graphics().fill(frame.x() + 2, frame.top() + 3, frame.x() + 2 + PlaceIcon.SIZE, frame.top() + 3 + PlaceIcon.SIZE,
                    frame.palette().card & 0x00FFFFFF | 0x90000000);
        }
        int textX = frame.x() + 24;
        int room = frame.w() - 24 - 10;
        int nameColour = !usable ? frame.palette().textOff : lit ? frame.palette().textStrong : frame.palette().text;
        frame.graphics().text(font, Ink.trim(font, name.getString(), room), textX, frame.top() + 3, nameColour, usable);
        Component line = detail.get();
        if (line != null) {
            frame.graphics().text(font, Ink.trim(font, line.getString(), room), textX, frame.top() + 13, usable ? detailColour.applyAsInt(frame.palette()) : frame.palette().textOff, false);
        }
        if (usable && hasChevron) {
            Glyphs.CHEVRON_RIGHT.draw(frame.graphics(), frame.x() + frame.w() - 6, frame.top() + (H - 8) / 2, lit ? frame.palette().accentHot : frame.palette().textOff);
        }
    }

    @Override
    public List<AbstractWidget> widgets() {
        return List.of(button);
    }

    @Override
    public boolean lightsUp() {
        return reachable.getAsBoolean();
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
