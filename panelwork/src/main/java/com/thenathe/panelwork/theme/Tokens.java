package com.thenathe.panelwork.theme;

/**
 * The panel flavour's colours by name, as constants: warm dark panels, one amber accent, soft cards.
 * {@link Palette#PANEL} holds the same values, and {@link Palette#FIELD} says where the field flavour differs.
 * A screen that is always a settings panel may use these directly; anything that can be drawn in either flavour
 * takes a {@link Palette}.
 */
public final class Tokens {
    /** Over the live world beside a docked panel: light enough to judge changes by. */
    public static final int WORLD_DIM_DOCKED = 0x38000000;
    public static final int WORLD_DIM_FULL = 0x90000000;

    public static final int PANEL = 0xF01E1A16;
    public static final int PANEL_EDGE = 0xFF3D342B;
    public static final int PANEL_SHADOW = 0x60000000;
    public static final int CARD = 0xFF29231D;
    public static final int CARD_EDGE = 0xFF3A3129;
    public static final int WELL = 0xFF14110E;
    public static final int WELL_EDGE = 0xFF0C0A08;
    public static final int RAISED = 0xFF3A3129;
    public static final int RAISED_HOT = 0xFF4A3F33;
    public static final int RULE = 0xFF352D25;
    public static final int HOVER = 0x18FFE7C4;

    public static final int TEXT = 0xFFF1E8D8;
    public static final int TEXT_DIM = 0xFFA99A84;
    public static final int TEXT_OFF = 0xFF6F6456;
    public static final int TEXT_STRONG = 0xFFFFFFFF;
    public static final int TITLE = 0xFFFFF4E2;

    public static final int ACCENT = 0xFFE8A33D;
    public static final int ACCENT_HOT = 0xFFF4B95E;
    public static final int ACCENT_DEEP = 0xFF9C6420;
    public static final int ACCENT_TEXT = 0xFF2A1A06;
    public static final int ACCENT_WASH = 0x33E8A33D;
    public static final int CAPTION = 0xFFD9A35A;

    public static final int CHANGED = 0xFFF0C062;
    public static final int GOOD = 0xFF93CF77;
    public static final int ERROR = 0xFFEF7B62;
    public static final int ERROR_PLATE = 0xFF7A3226;
    public static final int NOTICE = 0xFFD7B98A;
    /** What only counts after joining the world again. */
    public static final int REJOIN = 0xFF8FB8D8;

    /** The scrollbar's track, over whatever it lies on. */
    public static final int SCROLL_TRACK = 0x22FFFFFF;

    private Tokens() {
    }
}
