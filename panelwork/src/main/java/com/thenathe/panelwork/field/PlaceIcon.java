package com.thenathe.panelwork.field;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/**
 * The pictures of kinds of places: a badge in the kind's own colour with a light picture on it. They are the
 * icons Milestones made for its destinations, kept pixel for pixel, and ship with the kit as GUI sprites under
 * {@code panelwork:place/<id>}, 16 by 16. A resource pack replaces one by putting a square PNG of any size in its
 * place.
 *
 * <pre>{@code
 * PlaceIcon.HARBOUR.draw(graphics, x, y);                 // 16 by 16
 * PlaceIcon.byId(savedId).draw(graphics, x, y, 12);       // smaller, for a map
 * PlaceIcon.FORT.draw(graphics, x, y, 16, 0x80FFFFFF);    // half faded: out of reach
 * }</pre>
 */
public enum PlaceIcon {
    HOME(0xFFA8432F),
    VILLAGE(0xFFC77A22),
    MARKET(0xFF3E8E3A),
    FARM(0xFFB79A1E),
    MINE(0xFF5E6470),
    HARBOUR(0xFF2F6FA8),
    FORT(0xFF3B3A40),
    LANDMARK(0xFF7A4AA0);

    public static final int SIZE = 16;

    private final Identifier sprite;
    private final int colour;

    PlaceIcon(int colour) {
        this.sprite = Identifier.fromNamespaceAndPath("panelwork", "place/" + id());
        this.colour = colour;
    }

    /** The name the icon is saved and sent by: its lower-case name, such as "harbour". */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The GUI sprite, for code that draws sprites itself. */
    public Identifier sprite() {
        return sprite;
    }

    /** The badge's own colour, for a legend's line or a marker that goes with the icon. */
    public int colour() {
        return colour;
    }

    /** The icon with this id; an unknown id gives the landmark, so old or foreign data still shows something. */
    public static PlaceIcon byId(String id) {
        for (PlaceIcon icon : values()) {
            if (icon.id().equals(id)) {
                return icon;
            }
        }
        return LANDMARK;
    }

    public void draw(GuiGraphicsExtractor graphics, int x, int y) {
        draw(graphics, x, y, SIZE);
    }

    public void draw(GuiGraphicsExtractor graphics, int x, int y, int size) {
        graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, size, size);
    }

    /** Draws the icon multiplied by a colour: white leaves it as it is, and the alpha fades it. */
    public void draw(GuiGraphicsExtractor graphics, int x, int y, int size, int tint) {
        graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, size, size, tint);
    }
}
