package com.thenathe.panelwork.theme;

/**
 * One flavour's colours. Every component draws from a palette, so the same button, list or dialog can stand on a
 * settings panel or beside a map.
 *
 * <p>{@link #PANEL} is the look of settings and admin screens. {@link #FIELD} is for what a player uses in the
 * world (maps, signs, travel lists): the same dark panel and amber accent, with a bronze edge, parchment-toned
 * titles and the paper and ink that maps and plaques are drawn in. The paper, ink and frame colours have the same
 * values in both, so a map frame looks the same wherever it is put.
 */
public final class Palette {
    public static final Palette PANEL = new Palette(false);
    public static final Palette FIELD = new Palette(true);

    public final int worldDimDocked = Tokens.WORLD_DIM_DOCKED;
    public final int worldDimFull = Tokens.WORLD_DIM_FULL;

    public final int panel;
    public final int panelEdge;
    public final int panelShadow = Tokens.PANEL_SHADOW;
    public final int card;
    public final int cardEdge;
    public final int well = Tokens.WELL;
    public final int wellEdge = Tokens.WELL_EDGE;
    public final int raised;
    public final int raisedHot;
    public final int rule;
    public final int hover = Tokens.HOVER;

    public final int text = Tokens.TEXT;
    public final int textDim;
    public final int textOff = Tokens.TEXT_OFF;
    public final int textStrong = Tokens.TEXT_STRONG;
    public final int title;

    public final int accent = Tokens.ACCENT;
    public final int accentHot = Tokens.ACCENT_HOT;
    public final int accentDeep = Tokens.ACCENT_DEEP;
    public final int accentText = Tokens.ACCENT_TEXT;
    public final int accentWash = Tokens.ACCENT_WASH;
    public final int caption = Tokens.CAPTION;

    public final int changed = Tokens.CHANGED;
    public final int good = Tokens.GOOD;
    public final int error = Tokens.ERROR;
    public final int errorPlate = Tokens.ERROR_PLATE;
    public final int notice = Tokens.NOTICE;
    public final int rejoin = Tokens.REJOIN;
    public final int scrollTrack = Tokens.SCROLL_TRACK;

    /** A map's land where nothing is drawn, and the face of plaques and labels. */
    public final int paper = 0xFFE9D6A8;
    /** Paper in shade: unexplored land, the lower edge of a plaque. */
    public final int paperShade = 0xFFD3BD93;
    /** Paper that lets the map show through, behind a name on the map. */
    public final int paperLabel = 0xC8F3E6C4;
    /** The label of what is chosen on a map. */
    public final int paperChosen = 0xFFFFE08A;
    /** Writing and lines on paper. Drawn without shadow. */
    public final int ink = 0xFF3B2A18;
    public final int inkDim = 0xFF7D6F55;
    /** The map frame's outer and inner line, and between them its bronze. */
    public final int frameDark = 0xFF3B2A1A;
    public final int frameLight = 0xFF8A6844;

    private final boolean field;

    private Palette(boolean field) {
        this.field = field;
        panel = field ? 0xF0221B14 : Tokens.PANEL;
        panelEdge = field ? 0xFF6B5636 : Tokens.PANEL_EDGE;
        card = field ? 0xFF2B231A : Tokens.CARD;
        cardEdge = field ? 0xFF4D3E2B : Tokens.CARD_EDGE;
        raised = field ? 0xFF3D3226 : Tokens.RAISED;
        raisedHot = field ? 0xFF4F4130 : Tokens.RAISED_HOT;
        rule = field ? 0xFF43362A : Tokens.RULE;
        textDim = field ? 0xFFB09C78 : Tokens.TEXT_DIM;
        title = field ? 0xFFE8D4AE : Tokens.TITLE;
    }

    /** Whether this is the field flavour, for the few shapes that differ and not only the colours. */
    public boolean isField() {
        return field;
    }
}
