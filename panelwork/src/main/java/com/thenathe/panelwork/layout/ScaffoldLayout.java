package com.thenathe.panelwork.layout;

/**
 * Where everything on a scaffold screen goes, worked out on every resize from the window's size in GUI pixels.
 * Docked, the panel sits at the left over the live world; otherwise it is centred and wider. On short windows the
 * tab icons run in a row above the list instead of down the side, and the search box moves onto the title line.
 * Nothing is ever scaled: the layout gives way in fixed steps.
 *
 * <p>The numbers are those of Lightwork's settings screen, so a screen laid out by this stands where that one does.
 */
public final class ScaffoldLayout {
    public static final int PAD = 6;
    public static final int MARGIN = 4;
    public static final int TITLE_H = 14;
    public static final int SEARCH_H = 16;
    public static final int FOOTER_H = 18;
    /** The height of a tab kept apart at the bottom of the side list, such as Credits. */
    public static final int PINNED_H = 16;
    public static final int MAX_FULL_W = 760;
    private static final int MIN_TAB_STEP = 13;
    private static final int COMPACT_BELOW_H = 260;
    /** The description box is only shown when the list and the box together have this much height. */
    private static final int DESCRIBE_MIN_BODY = 150;
    /** The smallest box: a name and one line of description. */
    public static final int DESCRIBE_MIN_H = 30;

    /**
     * What the screen has.
     *
     * @param tabs        how many tabs the side list shows, the pinned one not counted; 0 for a screen without tabs
     * @param pinnedTab   whether one more tab stands apart at the bottom of the side list
     * @param search      whether there is a search field
     * @param description whether a description box may take room under the list
     * @param dockable    whether the panel may dock at the left when the window is wide enough
     */
    public record Parts(int tabs, boolean pinnedTab, boolean search, boolean description, boolean dockable) {
        /** A plain screen: a title, a list and a footer in a centred panel. */
        public static final Parts PLAIN = new Parts(0, false, false, false, false);
    }

    private final Parts parts;
    private final boolean docked;
    private final int panelX;
    private final int panelY;
    private final int panelW;
    private final int panelH;
    private final boolean compact;
    private final int searchX;
    private final int searchY;
    private final int searchW;
    private final int bodyY;
    private final int tabW;
    private final int tabStep;
    private final int tabItemH;
    private final boolean tabLabels;
    private final boolean tabsAcross;
    private final int listX;
    private final int listY;
    private final int listW;
    private final int describeMaxH;
    private final int describeH;

    private ScaffoldLayout(int width, int height, boolean fullScreenWanted, Parts parts, int describeWanted) {
        this.parts = parts;
        int dockedW = Math.clamp(Math.round(width * 0.46F), 300, 460);
        docked = parts.dockable() && !fullScreenWanted && width >= 420 && width - dockedW >= 160;
        panelW = docked ? dockedW : Math.min(width - 2 * MARGIN, MAX_FULL_W);
        panelX = docked ? MARGIN : (width - panelW) / 2;
        panelY = MARGIN;
        panelH = height - 2 * MARGIN;
        int inner = panelW - 2 * PAD;
        int left = panelX + PAD;

        compact = height < COMPACT_BELOW_H;
        if (compact) {
            // Search shares the title line; the title takes what it needs first.
            searchX = left + Math.min(inner / 2, 150);
            searchY = titleY() - 1;
            searchW = left + inner - 18 - searchX;
            bodyY = titleY() + SEARCH_H + 4;
        } else {
            searchX = left;
            searchY = titleY() + TITLE_H + 2;
            searchW = inner;
            bodyY = parts.search() ? searchY + SEARCH_H + 6 : searchY;
        }

        int tabs = parts.tabs() + (parts.pinnedTab() ? 1 : 0);
        if (tabs == 0) {
            tabLabels = false;
            tabsAcross = false;
            tabW = 0;
            tabStep = 0;
            tabItemH = 0;
            listX = left + 5;
            listY = bodyY;
            listW = inner - 10;
        } else {
            boolean labels = inner >= 340;
            int pinnedRoom = parts.pinnedTab() ? PINNED_H + 4 : 0;
            int downStep = Math.min(18, (bodyBottom() - bodyY - pinnedRoom) / Math.max(1, parts.tabs()));
            tabsAcross = downStep < MIN_TAB_STEP;
            if (tabsAcross) {
                tabStep = Math.max(14, Math.min(18, inner / (parts.tabs() + 1)));
                tabItemH = 15;
                tabLabels = false;
                tabW = inner;
                listX = left + 2;
                listY = bodyY + tabItemH + 5;
            } else {
                tabStep = downStep;
                tabItemH = Math.min(16, downStep - 1);
                tabLabels = labels;
                tabW = labels ? Math.clamp(Math.round(inner * 0.32F), 92, 140) : 22;
                listX = left + tabW + 8;
                listY = bodyY;
            }
            listW = left + inner - 5 - listX;
        }

        // The box grows to fit the description it shows, up to two fifths of the height, so the list above always
        // keeps the larger share.
        int body = bodyBottom() - listY;
        describeMaxH = parts.description() && body >= DESCRIBE_MIN_BODY ? Math.max(DESCRIBE_MIN_H, body * 2 / 5) : 0;
        describeH = describeMaxH == 0 ? 0 : Math.clamp(describeWanted, DESCRIBE_MIN_H, describeMaxH);
    }

    public static ScaffoldLayout of(int width, int height, boolean fullScreenWanted, Parts parts) {
        return new ScaffoldLayout(width, height, fullScreenWanted, parts, DESCRIBE_MIN_H);
    }

    /** The same layout with the description box this high, kept between its smallest and largest size. */
    public static ScaffoldLayout of(int width, int height, boolean fullScreenWanted, Parts parts, int describeH) {
        return new ScaffoldLayout(width, height, fullScreenWanted, parts, describeH);
    }

    public Parts parts() {
        return parts;
    }

    public boolean docked() {
        return docked;
    }

    public int panelX() {
        return panelX;
    }

    public int panelY() {
        return panelY;
    }

    public int panelW() {
        return panelW;
    }

    public int panelH() {
        return panelH;
    }

    public int panelRight() {
        return panelX + panelW;
    }

    /** The left edge of everything inside the panel, and the width it has. */
    public int left() {
        return panelX + PAD;
    }

    public int inner() {
        return panelW - 2 * PAD;
    }

    /** Whether the window is so short that the search field shares the title line. */
    public boolean compact() {
        return compact;
    }

    public int titleY() {
        return panelY + PAD;
    }

    public int searchX() {
        return searchX;
    }

    public int searchY() {
        return searchY;
    }

    public int searchW() {
        return searchW;
    }

    /** Where the tabs and the list begin. */
    public int bodyY() {
        return bodyY;
    }

    /** Where the list (and the description box under it) must end, above the footer's rule. */
    public int bodyBottom() {
        return footerY() - 5;
    }

    public int footerY() {
        return panelY + panelH - PAD - FOOTER_H;
    }

    /** Whether the tabs show their names beside the icons. */
    public boolean tabLabels() {
        return tabLabels;
    }

    /** Whether the tabs are a row of icons above the list. */
    public boolean tabsAcross() {
        return tabsAcross;
    }

    public int tabW() {
        return tabW;
    }

    public int tabItemW() {
        return tabsAcross ? tabStep - 1 : tabW;
    }

    public int tabItemH() {
        return tabItemH;
    }

    public int tabX(int index) {
        return tabsAcross ? left() + index * tabStep : left();
    }

    public int tabY(int index) {
        return tabsAcross ? bodyY : bodyY + index * tabStep;
    }

    /** Where the pinned tab goes: the end of the icon row, or the bottom of the column. */
    public int pinnedTabX() {
        return tabsAcross ? left() + tabW - tabStep : left();
    }

    public int pinnedTabY() {
        return tabsAcross ? bodyY : bodyBottom() - PINNED_H;
    }

    public int listX() {
        return listX;
    }

    public int listY() {
        return listY;
    }

    public int listW() {
        return listW;
    }

    public int listBottom() {
        return describeH > 0 ? bodyBottom() - describeH - 4 : bodyBottom();
    }

    public int listH() {
        return listBottom() - listY;
    }

    /**
     * The list's height with the description box at its largest. The list scrolls against this height, so its
     * last row can always be brought up clear of the biggest box.
     */
    public int shortestListH() {
        return describeMaxH == 0 ? listH() : bodyBottom() - describeMaxH - 4 - listY;
    }

    public int describeY() {
        return listBottom() + 4;
    }

    /** The description box's height; 0 when there is no room for one. */
    public int describeH() {
        return describeH;
    }

    public int describeMaxH() {
        return describeMaxH;
    }
}
