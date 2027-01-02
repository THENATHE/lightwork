package com.thenathe.panelwork.draw;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The kit's own glyphs: small one-colour pictures drawn with fills, so no screen ships icon textures. Each is a
 * grid of rows where '#' is a lit pixel.
 */
public enum Glyphs implements Glyph {
    UNDO(
            "..#.....",
            ".##.....",
            "#######.",
            ".##....#",
            "..#....#",
            "......#.",
            "..####.."),
    CHEVRON_RIGHT(
            "#...",
            "##..",
            ".##.",
            "..##",
            ".##.",
            "##..",
            "#..."),
    CHEVRON_LEFT(
            "...#",
            "..##",
            ".##.",
            "##..",
            ".##.",
            "..##",
            "...#"),
    CHEVRON_DOWN(
            "#.....#",
            "##...##",
            ".##.##.",
            "..###..",
            "...#..."),
    CHEVRON_UP(
            "...#...",
            "..###..",
            ".##.##.",
            "##...##",
            "#.....#"),
    CHECK(
            ".......#",
            "......##",
            "#....##.",
            "##..##..",
            ".####...",
            "..##...."),
    CROSS(
            "#....#",
            "##..##",
            ".####.",
            ".####.",
            "##..##",
            "#....#"),
    MAGNIFIER(
            ".###...",
            "#...#..",
            "#...#..",
            "#...#..",
            ".####..",
            "....##.",
            ".....##"),
    /** Full screen. */
    EXPAND(
            "###..###",
            "##....##",
            "#.#..#.#",
            "........",
            "........",
            "#.#..#.#",
            "##....##",
            "###..###"),
    /** Dock the panel at the left. */
    DOCK(
            "###.....",
            "###.....",
            "###.....",
            "###.....",
            "###.....",
            "###.....",
            "###.....",
            "###....."),
    LINK(
            "...####",
            ".....##",
            "....#.#",
            "#..#..#",
            "#.#....",
            "#......",
            "#####.."),
    FLASK(
            ".###.",
            "..#..",
            "..#..",
            ".#.#.",
            "#...#",
            "#####"),
    EYE(
            "..###..",
            ".#...#.",
            "#..#..#",
            ".#...#.",
            "..###.."),
    EXCLAMATION(
            "#",
            "#",
            "#",
            "#",
            ".",
            "#"),
    /** Closer, on a map; more, on a stepper. */
    PLUS(
            "...##...",
            "...##...",
            "...##...",
            "########",
            "########",
            "...##...",
            "...##...",
            "...##..."),
    /** Further, on a map; less, on a stepper. */
    MINUS(
            "########",
            "########"),
    /** Show everything, on a map. */
    FIT(
            "###....###",
            "#........#",
            "#........#",
            "..........",
            "....##....",
            "....##....",
            "..........",
            "#........#",
            "#........#",
            "###....###"),
    /** Back to where the player stands, on a map. */
    CENTRE(
            ".....##.....",
            ".....##.....",
            "...######...",
            "..#......#..",
            "..#......#..",
            "###..##..###",
            "###..##..###",
            "..#......#..",
            "..#......#..",
            "...######...",
            ".....##.....",
            ".....##....."),
    /** A place marked on a map. */
    PIN(
            ".###.",
            "#####",
            "##.##",
            "#####",
            ".###.",
            "..#..",
            "..#..");

    private final PixelGlyph pixels;

    Glyphs(String... rows) {
        this.pixels = new PixelGlyph(rows);
    }

    @Override
    public int width() {
        return pixels.width();
    }

    @Override
    public int height() {
        return pixels.height();
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, int x, int y, int colour) {
        pixels.draw(graphics, x, y, colour);
    }
}
