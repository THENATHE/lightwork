package com.thenathe.panelwork.theme;

/** Sizes and times that more than one component keeps to, in GUI pixels and milliseconds. */
public final class Metrics {
    /** Padding inside a settings panel; dialogs use {@link #DIALOG_PAD}. */
    public static final int PAD = 6;
    public static final int DIALOG_PAD = 10;
    /** A line of text, and the height of a letter. */
    public static final int LINE = 10;
    public static final int LETTER = 8;

    public static final int ROW_H = 22;
    public static final int CONTROL_H = 16;
    public static final int FOOTER_BUTTON_H = 18;
    public static final int DIALOG_BUTTON_H = 20;
    public static final int SEARCH_H = 16;
    /** Between two buttons side by side. */
    public static final int BUTTON_GAP = 2;

    public static final int SCROLL_STEP = 20;
    public static final int SCROLLBAR_W = 3;
    public static final int TOOLTIP_W = 200;

    /** How long a two-click button waits for its second click. */
    public static final long ARMED_MS = 4000;
    /** How long a notice stays before it goes by itself. */
    public static final long NOTICE_MS = 4000;

    private Metrics() {
    }
}
