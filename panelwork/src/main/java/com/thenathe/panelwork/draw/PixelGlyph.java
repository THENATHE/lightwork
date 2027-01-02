package com.thenathe.panelwork.draw;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A glyph given as rows of text where '#' is a lit pixel. Every row has the same length. */
public final class PixelGlyph implements Glyph {
    private final String[] rows;

    public PixelGlyph(String... rows) {
        if (rows.length == 0) {
            throw new IllegalArgumentException("a glyph needs at least one row");
        }
        for (String row : rows) {
            if (row.length() != rows[0].length()) {
                throw new IllegalArgumentException("every row of a glyph has the same length");
            }
        }
        this.rows = rows.clone();
    }

    @Override
    public int width() {
        return rows[0].length();
    }

    @Override
    public int height() {
        return rows.length;
    }

    /** Whether the pixel in this column and row is lit. */
    public boolean isLit(int column, int row) {
        return rows[row].charAt(column) == '#';
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, int x, int y, int colour) {
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            int column = 0;
            while (column < line.length()) {
                if (line.charAt(column) != '#') {
                    column++;
                    continue;
                }
                int runEnd = column;
                while (runEnd < line.length() && line.charAt(runEnd) == '#') {
                    runEnd++;
                }
                graphics.fill(x + column, y + row, x + runEnd, y + row + 1, colour);
                column = runEnd;
            }
        }
    }
}
