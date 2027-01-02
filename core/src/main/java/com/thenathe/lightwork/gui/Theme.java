package com.thenathe.lightwork.gui;

import com.thenathe.lightwork.config.Cost;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Tokens;

/**
 * Lightwork's colours: warm dark panels, one amber accent, and soft cards. Colours are
 * 0xAARRGGBB. Sub-screens (such as the overlays hierarchy editor) should draw with these too.
 *
 * <p>The values are Panelwork's ({@link Tokens}), the interface kit Lightwork shares with the other mods; this
 * class keeps the names the screens were written with and adds the colours only Lightwork has.
 */
public final class Theme {
    /** Over the live world while the screen is docked: light enough to judge changes by. */
    public static final int WORLD_DIM_DOCKED = Tokens.WORLD_DIM_DOCKED;
    public static final int WORLD_DIM_FULL = Tokens.WORLD_DIM_FULL;

    public static final int PANEL = Tokens.PANEL;
    public static final int PANEL_EDGE = Tokens.PANEL_EDGE;
    public static final int PANEL_SHADOW = Tokens.PANEL_SHADOW;
    public static final int CARD = Tokens.CARD;
    public static final int CARD_EDGE = Tokens.CARD_EDGE;
    public static final int WELL = Tokens.WELL;
    public static final int WELL_EDGE = Tokens.WELL_EDGE;
    public static final int RAISED = Tokens.RAISED;
    public static final int RAISED_HOT = Tokens.RAISED_HOT;
    public static final int RULE = Tokens.RULE;
    public static final int HOVER = Tokens.HOVER;

    public static final int TEXT = Tokens.TEXT;
    public static final int TEXT_DIM = Tokens.TEXT_DIM;
    public static final int TEXT_OFF = Tokens.TEXT_OFF;
    public static final int TEXT_STRONG = Tokens.TEXT_STRONG;
    public static final int TITLE = Tokens.TITLE;

    public static final int ACCENT = Tokens.ACCENT;
    public static final int ACCENT_HOT = Tokens.ACCENT_HOT;
    public static final int ACCENT_DEEP = Tokens.ACCENT_DEEP;
    public static final int ACCENT_TEXT = Tokens.ACCENT_TEXT;
    public static final int ACCENT_WASH = Tokens.ACCENT_WASH;
    public static final int CAPTION = Tokens.CAPTION;

    public static final int CHANGED = Tokens.CHANGED;
    public static final int GOOD = Tokens.GOOD;
    public static final int ERROR = Tokens.ERROR;
    public static final int ERROR_PLATE = Tokens.ERROR_PLATE;
    public static final int NOTICE = Tokens.NOTICE;
    /** What only counts after joining the world again. */
    public static final int REJOIN = Tokens.REJOIN;

    private Theme() {
    }

    public static int costColour(Cost cost) {
        return switch (cost) {
            case FREE -> 0xFF7FB069;
            case LOW -> 0xFFB8C26A;
            case MEDIUM -> ACCENT;
            case HIGH -> 0xFFE2694E;
        };
    }

    /** Frame time colour: green under 60 FPS' budget, amber under 30 FPS', red above. */
    public static int frameTimeColour(double millis) {
        if (millis <= 16.7) {
            return GOOD;
        }
        return millis <= 33.4 ? ACCENT : ERROR;
    }

    /** Moves each channel a fraction of the way toward white (positive) or black (negative), keeping alpha. */
    public static int shade(int argb, float amount) {
        return Colours.shade(argb, amount);
    }

    public static int withAlpha(int argb, int alpha) {
        return Colours.withAlpha(argb, alpha);
    }
}
