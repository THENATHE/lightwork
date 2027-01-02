package com.thenathe.panelwork.layout;

/**
 * A dialog's panel: as wide as asked for or as the window allows, centred, never nearer than 4 to the top. When
 * the text is too tall for the window the panel takes the window's height and the text scrolls; the buttons stay
 * in view.
 *
 * @param textH   the height in which the paragraphs show
 * @param scrolls whether the paragraphs are taller than that
 */
public record DialogLayout(int x, int y, int w, int h, int textY, int textH, int buttonY, boolean scrolls) {
    public static final int PAD = 10;
    public static final int LINE = 10;
    public static final int BUTTON_H = 20;
    public static final int BUTTON_GAP = 4;
    private static final int TITLE_TO_TEXT = 16;

    /** The panel's width for a window this wide. */
    public static int width(int windowW, int mostW) {
        return Math.min(mostW, windowW - 16);
    }

    /**
     * @param lines   the wrapped lines of all paragraphs, the empty lines between them included
     * @param buttons whether there is a row of buttons
     */
    public static DialogLayout of(int windowW, int windowH, int mostW, int lines, boolean buttons) {
        int w = width(windowW, mostW);
        int footer = buttons ? PAD + BUTTON_H : 0;
        int fullH = PAD + TITLE_TO_TEXT + lines * LINE + footer + PAD;
        int h = Math.min(fullH, windowH - 8);
        int x = (windowW - w) / 2;
        int y = Math.max(4, (windowH - h) / 2);
        int textY = y + PAD + TITLE_TO_TEXT;
        int buttonY = y + h - PAD - BUTTON_H;
        int textH = (buttons ? buttonY - PAD : y + h - PAD) - textY;
        return new DialogLayout(x, y, w, h, textY, textH, buttonY, lines * LINE > textH);
    }

    public int inner() {
        return w - 2 * PAD;
    }

    /** The place and width of each of {@code count} buttons that share the inner width, 4 apart. */
    public int[][] buttons(int count) {
        int[][] places = new int[count][2];
        int each = (inner() - BUTTON_GAP * (count - 1)) / count;
        for (int i = 0; i < count; i++) {
            places[i][0] = x + PAD + i * (each + BUTTON_GAP);
            places[i][1] = i == count - 1 ? x + w - PAD - places[i][0] : each;
        }
        return places;
    }
}
