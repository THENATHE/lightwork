package com.thenathe.panelwork.draw;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Pictures that say what a page is about: for the tabs of a settings screen, a subheading or a button. Like
 * {@link Glyphs} they are one colour and drawn with fills; none is larger than 11 by 11, the room a tab has.
 * {@link Glyphs} are what a control does (a cross, a chevron, a plus); these are subjects.
 *
 * <p>Pick the one that shows the page's subject, and draw a new one with {@link PixelGlyph} when none does. Two
 * tabs of one screen never share a picture.
 */
public enum TopicGlyphs implements Glyph {
    // Who and where a page's settings belong to

    /** Settings in general. */
    GEAR(
            "...###...",
            ".#.###.#.",
            ".#######.",
            "###...###",
            "###...###",
            "###...###",
            ".#######.",
            ".#.###.#.",
            "...###..."),
    /** This player's own choices. */
    PLAYER(
            "..###..",
            "..###..",
            "..###..",
            "...#...",
            ".#####.",
            "#######",
            "#######"),
    /** What only this computer shows. */
    SCREEN(
            "#########",
            "#.......#",
            "#.......#",
            "#.......#",
            "#########",
            "...###...",
            "..#####.."),
    /** The world's or the server's rules. */
    GLOBE(
            "..#####..",
            ".#..#..#.",
            "#...#...#",
            "#...#...#",
            "#########",
            "#...#...#",
            "#...#...#",
            ".#..#..#.",
            "..#####.."),
    /** Help, and how something is done. */
    HELP(
            ".###.",
            "#...#",
            "....#",
            "..##.",
            "..#..",
            ".....",
            "..#.."),
    /** Key bindings. */
    KEYS(
            ".#######.",
            "#.......#",
            "#.#...#.#",
            "#.#.#.#.#",
            "#..#.#..#",
            "#.......#",
            ".#######."),
    LOCK(
            "..###..",
            ".#...#.",
            ".#...#.",
            "#######",
            "###.###",
            "###.###",
            "#######"),

    // Things

    /** An open book: rules, a table of what there is. */
    BOOK(
            "####.####",
            "#...#...#",
            "#...#...#",
            "#...#...#",
            "#...#...#",
            "####.####",
            "....#...."),
    /** A closed book with lines on its cover: records. */
    LEDGER(
            ".#######",
            "#.#....#",
            "#.#.##.#",
            "#.#....#",
            "#.#.##.#",
            "#.#....#",
            "#.######",
            ".#######"),
    /** Time: what goes on while nobody is there. */
    CLOCK(
            "..#####..",
            ".#..#..#.",
            "#...#...#",
            "#...#...#",
            "#...###.#",
            "#.......#",
            "#.......#",
            ".#.....#.",
            "..#####.."),
    /** Containers and what they hold. */
    CHEST(
            "#########",
            "#.......#",
            "#.......#",
            "####.####",
            "#..###..#",
            "#.......#",
            "#########"),
    /** Trade. */
    EMERALD(
            "..###..",
            ".#...#.",
            "#.###.#",
            "#.###.#",
            "#.###.#",
            "#.###.#",
            ".#...#.",
            "..###.."),
    /** A written sign. */
    SIGN(
            "#########",
            "#.......#",
            "#.#####.#",
            "#.......#",
            "#.###...#",
            "#########",
            "....#....",
            "....#...."),
    /** A folded map. */
    MAP(
            "###..####",
            "#.####..#",
            "#.#..#..#",
            "#.#..#..#",
            "#.#..#..#",
            "#.#..#..#",
            "###..####",
            "..####..."),
    /** A small map with the player's arrow in the middle. */
    MINIMAP(
            "#########",
            "#.......#",
            "#...#...#",
            "#..###..#",
            "#.#####.#",
            "#...#...#",
            "#...#...#",
            "#.......#",
            "#########"),
    /** Direction and travel. */
    COMPASS(
            "..#####..",
            ".#.....#.",
            "#...###.#",
            "#....##.#",
            "#...#.#.#",
            "#..#....#",
            "#.#.....#",
            ".#.....#.",
            "..#####.."),
    /** A stick of chalk and its line. */
    CHALK(
            ".......##",
            "......###",
            ".....###.",
            "....###..",
            "...###...",
            "..##.....",
            ".#.......",
            "#.#######"),

    // Tools, fighting and magic

    SWORD(
            ".......##",
            "......###",
            ".....###.",
            "#...###..",
            "##.###...",
            ".####....",
            "..##.....",
            ".####....",
            "##..#...."),
    PICKAXE(
            "..#####..",
            ".#...###.",
            "....##.##",
            "...##...#",
            "..##....#",
            ".##......",
            "##.......",
            "#........"),
    /** Building and making. */
    HAMMER(
            "########",
            "########",
            "########",
            "...##...",
            "...##...",
            "...##...",
            "...##...",
            "...##..."),
    /** Repair. */
    ANVIL(
            "..#######",
            "########.",
            ".######..",
            "...###...",
            "...###...",
            "..#####..",
            ".#######."),
    /** Protection, durability. */
    SHIELD(
            "#######",
            "#.....#",
            "#.....#",
            "#.....#",
            ".#...#.",
            "..#.#..",
            "...#..."),
    /** Enchantment, something special. */
    SPARKLE(
            "....#....",
            "....#....",
            "...###...",
            "#########",
            "...###...",
            "....#....",
            "....#...."),
    /** Sudden effects. */
    BOLT(
            "....##",
            "...##.",
            "..##..",
            ".#####",
            "...##.",
            "..##..",
            ".##...",
            "##...."),
    /** Rising bars: levels, growth. */
    BARS(
            "......##",
            "......##",
            "...##.##",
            "...##.##",
            "##.##.##",
            "##.##.##",
            "##.##.##"),

    // Creatures

    /** Animals and pets. */
    PAW(
            "..##.##..",
            "..##.##..",
            "##.....##",
            "##.###.##",
            "..#####..",
            ".#######.",
            ".#######.",
            "..##.##.."),
    /** Danger: hostile mobs, curses. */
    SKULL(
            ".#####.",
            "#######",
            "#..#..#",
            "#..#..#",
            "#######",
            ".#####.",
            ".#.#.#."),
    /** Death and what is left behind. */
    GRAVE(
            "..###..",
            ".#####.",
            ".##.##.",
            ".#...#.",
            ".##.##.",
            ".##.##.",
            ".#####.",
            "#######"),
    /** Spawning. */
    EGG(
            "..###..",
            ".#####.",
            ".##.##.",
            "#######",
            "#.###.#",
            "#######",
            ".##.##.",
            "..###.."),
    /** A copper golem. */
    GOLEM(
            "....#....",
            "....#....",
            ".#######.",
            ".#######.",
            "##.###.##",
            ".#######.",
            ".###.###.",
            "..#####.."),

    // Blocks and places

    /** One block: placing. */
    CUBE(
            "....#....",
            "..##.##..",
            "##.....##",
            "#.##.##.#",
            "#...#...#",
            "#...#...#",
            "##..#..##",
            "..##.##..",
            "....#...."),
    /** A block in parts: shapes smaller than a block. */
    PIECES(
            "####.####",
            "####.####",
            "####.####",
            "####.####",
            ".........",
            "####.....",
            "####.....",
            "####.....",
            "####....."),
    /** Building. */
    BRICKS(
            "#########",
            "#...#...#",
            "#########",
            "#.#...#.#",
            "#########",
            "#...#...#",
            "#########"),
    STAIRS(
            "###......",
            "###......",
            "######...",
            "######...",
            "#########",
            "#########"),
    /** Terrain. */
    MOUNTAIN(
            "......#..",
            ".....###.",
            "....#####",
            "..#######",
            ".########",
            "#########"),
    /** A house: a village, structures. */
    HOUSE(
            "....#....",
            "...###...",
            "..#####..",
            ".#######.",
            ".##...##.",
            ".##...##.",
            ".##...##."),
    TOWER(
            "#.#.#",
            "#####",
            ".###.",
            ".###.",
            ".#.#.",
            ".#.#.",
            "#####"),
    /** A tavern. */
    MUG(
            "######..",
            "#....###",
            "#....#.#",
            "#....#.#",
            "#....###",
            "######..");

    private final PixelGlyph pixels;

    TopicGlyphs(String... rows) {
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
