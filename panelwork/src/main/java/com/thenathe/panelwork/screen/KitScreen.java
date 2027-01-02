package com.thenathe.panelwork.screen;

import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.layout.ScaffoldLayout;
import com.thenathe.panelwork.list.Caption;
import com.thenathe.panelwork.list.ItemRow;
import com.thenathe.panelwork.list.KitList;
import com.thenathe.panelwork.list.ListBuilder;
import com.thenathe.panelwork.list.ListEntry;
import com.thenathe.panelwork.list.PageHeader;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import com.thenathe.panelwork.widget.KeyBindButton;
import com.thenathe.panelwork.widget.NoticeBar;
import com.thenathe.panelwork.widget.PlateButton;
import com.thenathe.panelwork.widget.PopupList;
import com.thenathe.panelwork.widget.SearchField;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The scaffold of a settings screen: a title line, an optional search field and side list of tabs, one scrolling
 * list, a box that describes the row pointed at, and a footer. A subclass says which tabs there are and writes
 * each tab's entries; everything else (the layout at any window size, scrolling, folding, search, the popup of
 * dropdowns, keyboard focus, key-bind listening) is done here.
 *
 * <pre>{@code
 * public final class MySettings extends KitScreen {
 *     public MySettings(Screen parent) {
 *         super(Component.literal("My mod"), parent, Flavour.PANEL);
 *     }
 *
 *     protected void buildList(String tab, ListBuilder list) {
 *         list.caption(Component.literal("General"));
 *         list.toggle(Component.literal("Enabled"), config::enabled, config::setEnabled);
 *     }
 * }
 * }</pre>
 *
 * The game keeps running behind the screen and is not blurred. Settings should be saved in {@link #removed()},
 * which runs however the screen goes away.
 */
public abstract class KitScreen extends Screen {
    /** One tab of the side list. The glyph is drawn in the text's colour. */
    public record Tab(String id, Component name, Glyph icon) {
    }

    /** Takes the footer's buttons. Those at the left come in the order they are added; Done is at the right. */
    public final class Footer {
        private int leftX = layout.left();
        private int rightX = layout.panelRight() - ScaffoldLayout.PAD;

        /** A button at the left, as wide as its words need. */
        public PlateButton left(Component words, Runnable action) {
            int w = font.width(words) + 12;
            PlateButton button = place(new PlateButton(leftX, layout.footerY(), w, ScaffoldLayout.FOOTER_H, words, action));
            leftX += w + Metrics.BUTTON_GAP;
            return button;
        }

        /** A button at the left with a glyph before its words. */
        public PlateButton left(Glyph glyph, Component words, Runnable action) {
            int w = font.width(words) + glyph.width() + 16;
            PlateButton button = place(new PlateButton(leftX, layout.footerY(), w, ScaffoldLayout.FOOTER_H, words, action).glyph(glyph));
            leftX += w + Metrics.BUTTON_GAP;
            return button;
        }

        /** A button at the right, left of those already there. */
        public PlateButton right(Component words, Runnable action) {
            int w = Math.max(46, font.width(words) + 14);
            rightX -= w;
            PlateButton button = place(new PlateButton(rightX, layout.footerY(), w, ScaffoldLayout.FOOTER_H, words, action));
            rightX -= Metrics.BUTTON_GAP;
            return button;
        }

        /** The usual Done button, which closes the screen. */
        public PlateButton done() {
            return right(CommonComponents.GUI_DONE, KitScreen.this::onClose);
        }

        private PlateButton place(PlateButton button) {
            button.usePalette(palette);
            return addRenderableWidget(button);
        }
    }

    private static final int TAB_ICON = 11;
    private static final int DESCRIBE_PAD_TOP = 5;
    private static final int DESCRIBE_PAD_BOTTOM = 4;

    protected final Screen parent;
    protected final Palette palette;
    protected final PopupList popup = new PopupList();
    private final KitList list = new KitList();
    private final NoticeBar notice = new NoticeBar();
    private final Set<String> folded = new HashSet<>();
    private final Set<String> seenCaptions = new HashSet<>();
    private final List<AbstractWidget> listWidgets = new ArrayList<>();
    private ScaffoldLayout layout;
    private List<Tab> tabs = List.of();
    private String tab;
    private String query = "";
    private boolean fullScreen;
    private SearchField search;
    private ListEntry described;

    protected KitScreen(Component title, Screen parent, Flavour flavour) {
        super(title);
        this.parent = parent;
        this.palette = flavour.palette();
        popup.usePalette(palette);
        list.setPalette(palette);
    }

    // What a subclass says about itself

    /** The tabs of the side list. Empty, as it is unless overridden, for a screen with one list and no tabs. */
    protected List<Tab> tabs() {
        return List.of();
    }

    /**
     * Writes the entries of one tab.
     *
     * @param tab the tab's id, or null on a screen without tabs
     */
    protected abstract void buildList(String tab, ListBuilder list);

    /** Adds the footer's buttons. Unless overridden there is only Done. */
    protected void buildFooter(Footer footer) {
        footer.done();
    }

    /** Whether there is a search field, which looks through the names on every tab. */
    protected boolean hasSearch() {
        return false;
    }

    /** Whether the panel docks at the left of a wide window, so the world can be watched beside it. */
    protected boolean isDockable() {
        return false;
    }

    /** Whether a box under the list describes the row pointed at. Without it descriptions are tooltips. */
    protected boolean hasDescriptionBox() {
        return true;
    }

    /** Dim words after the title, such as how many settings are changed; null for none. */
    protected Component subtitle() {
        return null;
    }

    // Building

    public ScaffoldLayout layout() {
        return layout;
    }

    /** The id of the open tab, or null without tabs. */
    public String openTab() {
        return tab;
    }

    public void openTab(String id) {
        leaveList();
        tab = id;
        query = "";
        if (search != null) {
            search.setValue("");
        }
        popup.close();
        rebuildList();
        list.scrollToTop();
    }

    /** Shows a notice over the footer for a few seconds, and narrates it; null takes the current one away. */
    public void say(Component text, NoticeBar.Tone tone) {
        notice.say(text, tone);
    }

    private boolean searching() {
        return !query.isEmpty();
    }

    /**
     * Before the list shows something else (another tab, or what a search found): keeps which of its sections are
     * folded under the tab they belong to, and empties it so they aren't kept again under the next one.
     */
    private void leaveList() {
        rememberFolds();
        list.setEntries(List.of());
    }

    private ScaffoldLayout layoutFor(int describeH) {
        ScaffoldLayout.Parts parts = new ScaffoldLayout.Parts(tabs.size(), false, hasSearch(), hasDescriptionBox(), isDockable());
        return ScaffoldLayout.of(width, height, fullScreen, parts, describeH);
    }

    @Override
    protected void init() {
        tabs = tabs();
        if (!tabs.isEmpty() && (tab == null || tabs.stream().noneMatch(each -> each.id().equals(tab)))) {
            tab = tabs.getFirst().id();
        }
        layout = layoutFor(ScaffoldLayout.DESCRIBE_MIN_H);
        listWidgets.clear();

        if (hasSearch()) {
            search = new SearchField(layout.searchX(), layout.searchY(), layout.searchW(), ScaffoldLayout.SEARCH_H, Component.translatable("panelwork.search"));
            search.usePalette(palette);
            search.setValue(query);
            search.setResponder(text -> {
                leaveList();
                query = text.strip();
                rebuildList();
                list.scrollToTop();
            });
            addRenderableWidget(search);
        }
        if (isDockable() && (layout.docked() || ScaffoldLayout.of(width, height, false, layout.parts()).docked())) {
            Component label = Component.translatable(layout.docked() ? "panelwork.full_screen" : "panelwork.dock");
            PlateButton toggle = new PlateButton(layout.panelRight() - 20, layout.titleY() - 2, 14, 14, label, () -> {
                fullScreen = !fullScreen;
                rebuildWidgets();
            }).glyphOnly(layout.docked() ? Glyphs.EXPAND : Glyphs.DOCK);
            toggle.usePalette(palette);
            toggle.setTooltip(Tooltip.create(label));
            addRenderableWidget(toggle);
        }
        for (int i = 0; i < tabs.size(); i++) {
            addRenderableWidget(new TabButton(layout.tabX(i), layout.tabY(i), layout.tabItemW(), layout.tabItemH(), tabs.get(i)));
        }
        rebuildList();
        buildFooter(new Footer());
    }

    /**
     * Writes the list again, as after something changed which rows there are. Folded sections stay folded, and a
     * list of texts that was being added to keeps the keyboard focus in its adding row, for the next text.
     */
    public void rebuildList() {
        Component addedTo = focusedAdder();
        rememberFolds();
        for (AbstractWidget widget : listWidgets) {
            removeWidget(widget);
        }
        listWidgets.clear();

        List<ListEntry> entries = searching() ? searchResults() : entriesOf(tab);
        applyFolds(entries);
        list.setEntries(entries);
        for (AbstractWidget widget : list.widgets()) {
            listWidgets.add(widget);
            addWidget(widget);
        }
        described = null;
        if (addedTo != null) {
            for (ListEntry entry : entries) {
                if (entry instanceof ItemRow row && row.isAdder() && row.name().equals(addedTo)) {
                    setFocused(row.field());
                    break;
                }
            }
        }
    }

    /** The name of the list whose adding row is being typed into, or null. */
    private Component focusedAdder() {
        if (getFocused() == null || !(list.entryOf(getFocused()) instanceof ItemRow row)) {
            return null;
        }
        return row.isAdder() && getFocused() == row.field() ? row.name() : null;
    }

    private List<ListEntry> entriesOf(String tabId) {
        ListBuilder builder = new ListBuilder(popup);
        buildList(tabId, builder);
        return builder.entries();
    }

    /** Rows whose name holds the search text, on every tab, under their tab's name. A caption that matches brings its rows. */
    private List<ListEntry> searchResults() {
        String wanted = query.toLowerCase(Locale.ROOT);
        List<ListEntry> results = new ArrayList<>();
        List<Tab> searched = tabs.isEmpty() ? List.of(new Tab(null, title, null)) : tabs;
        for (Tab each : searched) {
            List<ListEntry> found = new ArrayList<>();
            boolean captionMatches = false;
            for (ListEntry entry : entriesOf(each.id())) {
                boolean matches = entry.name() != null && entry.name().getString().toLowerCase(Locale.ROOT).contains(wanted);
                if (entry instanceof Caption) {
                    captionMatches = matches;
                } else if ((matches || captionMatches) && entry.isGrouped()) {
                    found.add(entry);
                }
            }
            if (!found.isEmpty()) {
                results.add(new PageHeader(each.name()));
                results.addAll(found);
            }
        }
        return results;
    }

    private String foldKey(Caption caption) {
        return tab + "/" + caption.name().getString();
    }

    private void rememberFolds() {
        if (searching()) {
            return;
        }
        for (ListEntry entry : list.entries()) {
            if (entry instanceof Caption caption) {
                if (caption.isFolded()) {
                    folded.add(foldKey(caption));
                } else {
                    folded.remove(foldKey(caption));
                }
            }
        }
    }

    private void applyFolds(List<ListEntry> entries) {
        for (ListEntry entry : entries) {
            // A caption seen for the first time keeps how it says it starts.
            if (entry instanceof Caption caption && !seenCaptions.add(foldKey(caption))) {
                caption.setFolded(folded.contains(foldKey(caption)));
            }
        }
    }

    // Drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // No blur: the world stays sharp behind a light dim, so changes can be judged as they're made.
        if (minecraft.level != null) {
            graphics.fill(0, 0, width, height, layout.docked() ? palette.worldDimDocked : palette.worldDimFull);
        } else {
            super.extractBackground(graphics);
        }
        Surfaces.panel(graphics, palette, layout.panelX(), layout.panelY(), layout.panelW(), layout.panelH());
        drawTitle(graphics);
        if (!tabs.isEmpty() && !layout.tabsAcross()) {
            int dividerX = layout.left() + layout.tabW() + 3;
            graphics.fill(dividerX, layout.bodyY(), dividerX + 1, layout.bodyBottom(), palette.rule);
        }
        int footerRuleY = layout.footerY() - 4;
        graphics.fill(layout.panelX() + 4, footerRuleY, layout.panelRight() - 4, footerRuleY + 1, palette.rule);
    }

    private void drawTitle(GuiGraphicsExtractor graphics) {
        int x = layout.left();
        int y = layout.titleY() + 2;
        graphics.text(font, title, x, y, palette.title, true);
        Component subtitle = subtitle();
        if (subtitle != null) {
            int subtitleX = x + font.width(title) + 8;
            int end = layout.compact() && hasSearch() ? layout.searchX() - 4 : layout.panelRight() - ScaffoldLayout.PAD - 18;
            graphics.text(font, Ink.trim(font, subtitle.getString(), end - subtitleX), subtitleX, y, palette.textDim, false);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        // While the popup is open, nothing under it reacts to the pointer.
        if (popup.isOpen()) {
            graphics.extractWithoutMouse(() -> extractBody(graphics));
        } else {
            extractBody(graphics);
        }
        popup.extract(graphics, graphics.mouseX(), graphics.mouseY());
        notice.extract(graphics, palette, layout.panelX() + ScaffoldLayout.PAD, layout.panelRight() - ScaffoldLayout.PAD, layout.footerY() - 8);
    }

    private void extractBody(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        ListEntry pointed = describedNow();
        if (pointed != null) {
            described = pointed;
        }
        layout = layoutFor(wantedDescribeH());
        list.place(layout.listX(), layout.listY(), layout.listW(), layout.listH(), layout.panelRight() - ScaffoldLayout.PAD + 1, layout.shortestListH());
        list.extract(graphics, font);
        if (searching() && list.entries().isEmpty()) {
            String line = Ink.trim(font, Component.translatable("panelwork.search.empty", query).getString(), layout.listW());
            graphics.text(font, line, layout.listX() + (layout.listW() - font.width(line)) / 2, layout.listY() + layout.listH() / 2 - 4, palette.textDim, false);
        }
        if (layout.describeH() > 0) {
            drawDescription(graphics);
        } else if (pointed != null && pointed.description() != null && list.hovered() == pointed) {
            graphics.setTooltipForNextFrame(font.split(pointed.description(), Metrics.TOOLTIP_W), graphics.mouseX(), graphics.mouseY());
        }
    }

    /** The entry under the pointer, else the one whose control has the keyboard focus. */
    private ListEntry describedNow() {
        ListEntry hovered = list.hovered();
        if (hovered != null && hovered.description() != null) {
            return hovered;
        }
        ListEntry focused = getFocused() == null ? null : list.entryOf(getFocused());
        return focused != null && focused.description() != null && minecraft.getLastInputType().isKeyboard() ? focused : null;
    }

    private List<FormattedCharSequence> describeLines() {
        int textW = layout.listW() - 2;
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (described == null) {
            lines.addAll(font.split(Component.translatable("panelwork.description.empty"), textW));
            return lines;
        }
        lines.addAll(font.split(described.name().copy().withStyle(ChatFormatting.BOLD), textW));
        lines.addAll(font.split(described.description(), textW));
        return lines;
    }

    private int wantedDescribeH() {
        return DESCRIBE_PAD_TOP + describeLines().size() * Metrics.LINE + (described == null ? 0 : 1) + DESCRIBE_PAD_BOTTOM;
    }

    private void drawDescription(GuiGraphicsExtractor graphics) {
        int x = layout.listX() - KitList.CARD_OVERHANG;
        int y = layout.describeY();
        int w = layout.listW() + 2 * KitList.CARD_OVERHANG;
        int h = layout.describeH();
        Surfaces.framed(graphics, x, y, w, h, palette.well, palette.cardEdge);
        graphics.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        List<FormattedCharSequence> lines = describeLines();
        int headingLines = described == null ? 0 : font.split(described.name().copy().withStyle(ChatFormatting.BOLD), layout.listW() - 2).size();
        int lineY = y + DESCRIBE_PAD_TOP;
        for (int i = 0; i < lines.size(); i++) {
            boolean heading = i < headingLines;
            int colour = heading ? palette.textStrong : described == null ? palette.textDim : palette.text;
            graphics.text(font, lines.get(i), x + 6, lineY, colour, heading);
            lineY += Metrics.LINE + (i == headingLines - 1 ? 1 : 0);
        }
        graphics.disableScissor();
    }

    /** A tab of the side list: its icon, and its name when there is room. The open one has an amber wash and bar. */
    private final class TabButton extends PlateButton {
        private final Tab shown;

        TabButton(int x, int y, int w, int h, Tab shown) {
            super(x, y, w, h, shown.name(), () -> openTab(shown.id()));
            this.shown = shown;
            usePalette(KitScreen.this.palette);
            if (!withLabel()) {
                setTooltip(Tooltip.create(shown.name()));
            }
        }

        private boolean withLabel() {
            return layout.tabLabels() && width >= 60;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics) {
            boolean open = !searching() && shown.id().equals(tab);
            boolean hot = lit();
            int x = getX();
            int y = getY();
            if (open) {
                Surfaces.rounded(graphics, x, y, width, height, palette.accentWash);
                graphics.fill(x, y + 1, x + 2, y + height - 1, palette.accent);
            } else if (hot) {
                Surfaces.rounded(graphics, x, y, width, height, palette.hover);
            }
            int colour = open ? palette.accentHot : hot ? palette.textStrong : palette.text;
            if (shown.icon() != null) {
                int iconColour = open || hot ? colour : palette.textDim;
                if (withLabel()) {
                    shown.icon().drawCentred(graphics, x + 5, y, TAB_ICON, height, iconColour);
                } else {
                    shown.icon().drawCentred(graphics, x, y, width, height, iconColour);
                }
            }
            if (withLabel()) {
                String text = Ink.trim(font, getMessage().getString(), width - 26);
                graphics.text(font, text, x + 20, y + (height - 8) / 2, colour, true);
            }
        }
    }

    // Input

    private boolean onListWidget(GuiEventListener child) {
        return listWidgets.contains(child);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (KeyBindButton.takeMouse(event) || popup.mouseClicked(event)) {
            return true;
        }
        if (list.mousePressed(event.x(), event.y())) {
            return true;
        }
        // Rows scrolled under the list's edges are partly drawn; they must not take clicks there.
        boolean inList = list.contains(event.x(), event.y());
        for (GuiEventListener child : children()) {
            if (onListWidget(child) != inList && onListWidget(child)) {
                continue;
            }
            if (child.mouseClicked(event, doubleClick)) {
                setFocused(child);
                setDragging(true);
                return true;
            }
        }
        setFocused(null);
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return list.mouseDragged(event.y()) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return list.mouseReleased() || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!popup.mouseScrolled(vertical)) {
            list.mouseScrolled(vertical);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (KeyBindButton.takeKey(event) || popup.keyPressed(event)) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void setFocused(GuiEventListener focused) {
        super.setFocused(focused);
        // Keyboard focus moving onto a row out of view scrolls it into view.
        if (focused instanceof AbstractWidget widget && onListWidget(widget) && minecraft.getLastInputType().isKeyboard()) {
            list.reveal(widget);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        KeyBindButton.stopListening();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Hands the screen's palette to a control added outside the list and the footer. */
    protected <T extends Themed> T themed(T control) {
        control.usePalette(palette);
        return control;
    }
}
