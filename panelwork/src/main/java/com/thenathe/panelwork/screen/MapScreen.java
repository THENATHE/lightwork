package com.thenathe.panelwork.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.draw.Tooltips;
import com.thenathe.panelwork.field.MapFrame;
import com.thenathe.panelwork.field.PlaceIcon;
import com.thenathe.panelwork.layout.MapScreenLayout;
import com.thenathe.panelwork.layout.MapView;
import com.thenathe.panelwork.list.KitList;
import com.thenathe.panelwork.list.ListBuilder;
import com.thenathe.panelwork.list.ListEntry;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import com.thenathe.panelwork.widget.NoticeBar;
import com.thenathe.panelwork.widget.PlateButton;
import com.thenathe.panelwork.widget.PopupList;
import com.thenathe.panelwork.widget.SearchField;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The scaffold of a screen that is a map: a heading line, the map in its frame, a column beside it with a list,
 * and a line under both with the map's four buttons, a line of words and the screen's own buttons. It is always in
 * the field flavour. A subclass draws what is on the map and says what the column and the two lines hold;
 * dragging, zooming, scrolling, the keyboard, notices and the layout at any window size are done here.
 *
 * <pre>{@code
 * public final class RoadsScreen extends MapScreen {
 *     public RoadsScreen() {
 *         super(Component.literal("Roads"), null);
 *     }
 *
 *     protected void drawMap(GuiGraphicsExtractor graphics, MapView view, int mouseX, int mouseY) {
 *         Marker.icon(graphics, palette, PlaceIcon.VILLAGE, (int) view.pixelX(120), (int) view.pixelY(-40), 16, false);
 *     }
 *
 *     protected void buildSide(ListBuilder side) {
 *         side.button(Component.literal("Chart a new road"), this::start);
 *     }
 * }
 * }</pre>
 *
 * The map keeps where it looks while the window is resized or the column is written again.
 */
public abstract class MapScreen extends Screen {
    /** Takes the controls of the heading line or of the line under the map. They stand at the right, in the order they are added. */
    public final class Bar {
        private final List<AbstractWidget> widgets = new ArrayList<>();
        private final int h;

        private Bar(int h) {
            this.h = h;
        }

        /** A button as wide as its words need. */
        public PlateButton button(Component words, Runnable action) {
            return add(new PlateButton(0, 0, font.width(words) + 12, h, words, action));
        }

        /** A square button with only a glyph; its words are its tooltip and what the narrator reads. */
        public PlateButton button(Glyph glyph, Component words, Runnable action) {
            PlateButton button = new PlateButton(0, 0, h + 2, h, words, action).glyphOnly(glyph);
            button.setTooltip(Tooltip.create(words));
            return add(button);
        }

        /** The usual Close button. */
        public PlateButton close() {
            return button(Component.translatable("panelwork.close"), MapScreen.this::onClose);
        }

        /** Any control, at the width it has. Its height should be no more than the line's, 16. */
        public <T extends AbstractWidget> T add(T widget) {
            if (widget instanceof Themed themed) {
                themed.usePalette(palette);
            }
            widgets.add(widget);
            return widget;
        }

        /** Lays the controls out from the right edge leftward and returns where the leftmost begins. */
        private int place(int right, int y) {
            int x = right;
            for (int i = widgets.size() - 1; i >= 0; i--) {
                AbstractWidget widget = widgets.get(i);
                x -= widget.getWidth();
                widget.setX(x);
                widget.setY(y + (h - widget.getHeight()) / 2);
                x -= Metrics.BUTTON_GAP;
            }
            return widgets.isEmpty() ? right : x;
        }
    }

    // Tab goes through the heading and the column first, then the map and the line under it, however often the
    // column is written again.
    private static final int SIDE_TAB_GROUP = 1;
    private static final int MAP_TAB_GROUP = 2;
    private static final int ZOOM_BUTTON_W = 18;
    private static final double BUTTON_ZOOM = 1.5;

    protected final Screen parent;
    protected final Palette palette = Palette.FIELD;
    protected final PopupList popup = new PopupList();
    private final KitList side = new KitList();
    private final NoticeBar notice = new NoticeBar();
    private final List<AbstractWidget> sideWidgets = new ArrayList<>();
    private MapScreenLayout layout;
    private MapFrame map;
    private SearchField search;
    private String query = "";
    private int headingEnd;
    private int headingWordsEnd;
    private int statusX;
    private int statusEnd;
    private boolean hasSideEntries;

    protected MapScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
        popup.usePalette(palette);
        side.setPalette(palette);
    }

    // What a subclass says about itself

    /** Draws what is on the map. (0, 0) is the paper's top left corner, and drawing is clipped to the paper. */
    protected abstract void drawMap(GuiGraphicsExtractor graphics, MapView view, int mouseX, int mouseY);

    /** A click on the map that wasn't a drag, at this place on the paper. */
    protected void clickMap(MapView view, double x, double y, boolean secondary) {
    }

    /** See {@link MapFrame.Content#press}: answer true to take the drag that follows. */
    protected boolean pressMap(MapView view, double x, double y, boolean secondary) {
        return false;
    }

    protected void dragMap(MapView view, double x, double y) {
    }

    protected void releaseMap(MapView view, double x, double y) {
    }

    /** Whether there is a column beside the map. It is there unless overridden; {@link #buildSide} fills it. */
    protected boolean hasSide() {
        return true;
    }

    /** Writes the column beside the map. Rows are as in any list; {@code side.button} is a button as wide as the column. */
    protected void buildSide(ListBuilder side) {
    }

    /** Whether a search field stands over the column. {@link #query} is what was typed; the column is written again on every change. */
    protected boolean hasSearch() {
        return false;
    }

    /** What is said in the column while it has no entries, such as why a list is empty; null for nothing. */
    protected Component emptySide() {
        return null;
    }

    /** Controls at the right of the heading line, such as which world the map shows. */
    protected void buildHeading(Bar heading) {
    }

    /** Controls at the right of the line under the map. Unless overridden there is only Close. */
    protected void buildFooter(Bar footer) {
        footer.close();
    }

    /** The heading; the screen's title unless overridden. */
    protected Component heading() {
        return title;
    }

    /** A place icon before the heading, for a map that belongs to a place; null for none. */
    protected PlaceIcon headingIcon() {
        return null;
    }

    /** Dim words after the heading; null for none. */
    protected Component subtitle() {
        return null;
    }

    /** A tooltip for the heading's words, such as what the subtitle means; null for none. */
    protected Component headingTip() {
        return null;
    }

    /** Words between the map's buttons and the screen's own, such as where the pointer is; null for none. */
    protected Component status() {
        return null;
    }

    /** What the "Show everything" button does. */
    protected void showEverything(MapView view) {
    }

    /** What the "Where I am" button does. */
    protected void showSelf(MapView view) {
    }

    /** Called once, when the map first has its size, to say where it looks. */
    protected void openMap(MapView view) {
        showEverything(view);
    }

    // For a subclass to use

    public MapFrame map() {
        return map;
    }

    public MapView view() {
        return map.view();
    }

    public MapScreenLayout layout() {
        return layout;
    }

    /** What is typed in the search field, stripped; empty without one. */
    public String query() {
        return query;
    }

    /** Says what came of the last thing asked for, over the bottom of the map. Null takes it away. */
    public void say(Component text, NoticeBar.Tone tone) {
        notice.say(text, tone);
    }

    /** The entries of the column as they were last written, top to bottom. */
    public List<ListEntry> sideEntries() {
        return side.entries();
    }

    /** The entry of the column that is pointed at, or else the one whose control has the keyboard's focus; null for none. */
    public ListEntry pointedEntry() {
        if (side.hovered() != null) {
            return side.hovered();
        }
        return getFocused() != null && minecraft.getLastInputType().isKeyboard() ? side.entryOf(getFocused()) : null;
    }

    /** Writes the column again, as after what it lists has changed. The scroll stays where it is. */
    public void rebuildSide() {
        for (AbstractWidget widget : sideWidgets) {
            removeWidget(widget);
        }
        sideWidgets.clear();
        ListBuilder builder = new ListBuilder(popup);
        if (layout.hasSide()) {
            buildSide(builder);
        }
        hasSideEntries = !builder.entries().isEmpty();
        side.setEntries(builder.entries());
        for (AbstractWidget widget : side.widgets()) {
            widget.setTabOrderGroup(SIDE_TAB_GROUP);
            sideWidgets.add(widget);
            addWidget(widget);
        }
    }

    // Building

    @Override
    protected void init() {
        layout = MapScreenLayout.of(width, height, hasSide());
        sideWidgets.clear();

        Bar heading = new Bar(Metrics.CONTROL_H);
        buildHeading(heading);
        headingEnd = heading.place(layout.right(), layout.headingY()) - 4;
        heading.widgets.forEach(this::addRenderableWidget);

        boolean isFirst = map == null;
        if (isFirst) {
            map = new MapFrame(layout.left(), layout.bodyY(), layout.mapW(), layout.bodyH(), title, new Content());
            map.usePalette(palette);
        } else {
            map.setX(layout.left());
            map.setY(layout.bodyY());
            map.setSize(layout.mapW(), layout.bodyH());
        }
        if (isFirst) {
            openMap(map.view());
        }

        int x = layout.left();
        x = zoomButton(x, Glyphs.PLUS, "panelwork.map.closer", () -> map.zoom(1 / BUTTON_ZOOM));
        x = zoomButton(x, Glyphs.MINUS, "panelwork.map.further", () -> map.zoom(BUTTON_ZOOM));
        x = zoomButton(x, Glyphs.FIT, "panelwork.map.fit", () -> showEverything(map.view()));
        x = zoomButton(x, Glyphs.CENTRE, "panelwork.map.centre", () -> showSelf(map.view()));
        statusX = x + 4;
        map.setTabOrderGroup(MAP_TAB_GROUP);
        addRenderableWidget(map);

        search = null;
        if (layout.hasSide() && hasSearch()) {
            search = new SearchField(layout.sideX(), layout.bodyY(), layout.sideW(), Metrics.SEARCH_H, Component.translatable("panelwork.search"));
            search.usePalette(palette);
            search.setValue(query);
            search.setResponder(text -> {
                query = text.strip();
                rebuildSide();
                side.scrollToTop();
            });
            addRenderableWidget(search);
        }
        rebuildSide();

        Bar footer = new Bar(MapScreenLayout.FOOTER_H);
        buildFooter(footer);
        statusEnd = footer.place(layout.right(), layout.footerY()) - 4;
        for (AbstractWidget widget : footer.widgets) {
            widget.setTabOrderGroup(MAP_TAB_GROUP);
            addRenderableWidget(widget);
        }
    }

    private int zoomButton(int x, Glyph glyph, String words, Runnable action) {
        Component name = Component.translatable(words);
        PlateButton button = new PlateButton(x, layout.footerY(), ZOOM_BUTTON_W, MapScreenLayout.FOOTER_H, name, action).glyphOnly(glyph);
        button.usePalette(palette);
        button.setTooltip(Tooltip.create(name));
        button.setTabOrderGroup(MAP_TAB_GROUP);
        addRenderableWidget(button);
        return x + ZOOM_BUTTON_W + Metrics.BUTTON_GAP;
    }

    private final class Content implements MapFrame.Content {
        @Override
        public void draw(GuiGraphicsExtractor graphics, MapView view, int mouseX, int mouseY) {
            drawMap(graphics, view, mouseX, mouseY);
        }

        @Override
        public void click(MapView view, double x, double y, boolean secondary) {
            clickMap(view, x, y, secondary);
        }

        @Override
        public boolean press(MapView view, double x, double y, boolean secondary) {
            return pressMap(view, x, y, secondary);
        }

        @Override
        public void drag(MapView view, double x, double y) {
            dragMap(view, x, y);
        }

        @Override
        public void release(MapView view, double x, double y) {
            releaseMap(view, x, y);
        }
    }

    // Drawing

    private int sideListY() {
        return layout.bodyY() + (search == null ? 0 : Metrics.SEARCH_H + 4);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level != null) {
            graphics.fill(0, 0, width, height, palette.worldDimFull);
        } else {
            super.extractBackground(graphics);
        }
        Surfaces.panel(graphics, palette, layout.panelX(), layout.panelY(), layout.panelW(), layout.panelH());
        drawHeading(graphics);
        Component words = status();
        if (words != null && statusEnd > statusX) {
            String line = Ink.trim(font, words.getString(), statusEnd - statusX);
            graphics.text(font, line, statusX, layout.footerY() + (MapScreenLayout.FOOTER_H - 8) / 2, palette.textDim, false);
        }
    }

    private void drawHeading(GuiGraphicsExtractor graphics) {
        int x = layout.left() + 1;
        int y = layout.headingY() + (Metrics.CONTROL_H - 8) / 2;
        PlaceIcon icon = headingIcon();
        if (icon != null) {
            icon.draw(graphics, x, layout.headingY() + 1, 14);
            x += 18;
        }
        String words = Ink.trim(font, heading().getString(), Math.max(0, headingEnd - x));
        graphics.text(font, words, x, y, palette.title, true);
        Component subtitle = subtitle();
        int subtitleX = x + font.width(words) + 8;
        headingWordsEnd = subtitleX - 8;
        if (subtitle != null && headingEnd - subtitleX > 20) {
            String shown = Ink.trim(font, subtitle.getString(), headingEnd - subtitleX);
            graphics.text(font, shown, subtitleX, y, palette.textDim, false);
            headingWordsEnd = subtitleX + font.width(shown);
        }
    }

    private boolean isOnHeadingWords(int mouseX, int mouseY) {
        return mouseX >= layout.left() && mouseX < headingWordsEnd && mouseY >= layout.headingY() && mouseY < layout.headingY() + Metrics.CONTROL_H;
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
        notice.extract(graphics, palette, map.getX(), map.getRight(), map.getBottom() - 8);
    }

    private void extractBody(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        Component tip = headingTip();
        if (tip != null && isOnHeadingWords(graphics.mouseX(), graphics.mouseY())) {
            Tooltips.show(graphics, font, tip);
        }
        if (!layout.hasSide()) {
            return;
        }
        int listY = sideListY();
        int listH = layout.bodyY() + layout.bodyH() - listY;
        int listX = layout.sideX() + KitList.CARD_OVERHANG;
        int listW = layout.sideW() - 2 * KitList.CARD_OVERHANG - 4;
        side.place(listX, listY, listW, listH);
        side.extract(graphics, font);
        Component empty = emptySide();
        if (!hasSideEntries && empty != null) {
            graphics.textWithWordWrap(font, empty, layout.sideX() + 2, listY + 4, layout.sideW() - 4, palette.textDim, false);
        }
    }

    // Input

    private boolean onSide(GuiEventListener child) {
        return sideWidgets.contains(child);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (popup.mouseClicked(event)) {
            return true;
        }
        if (side.mousePressed(event.x(), event.y())) {
            return true;
        }
        // Rows scrolled under the column's edges are partly drawn; they must not take clicks there.
        boolean inSide = layout.hasSide() && side.contains(event.x(), event.y());
        for (GuiEventListener child : children()) {
            if (onSide(child) && !inSide) {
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
        return side.mouseDragged(event.y()) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (side.mouseReleased()) {
            return true;
        }
        // The game passes on only the left button's release, and the map acts on the right one's too.
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT && isDragging() && getFocused() != null) {
            setDragging(false);
            return getFocused().mouseReleased(event);
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (popup.mouseScrolled(vertical)) {
            return true;
        }
        if (layout.hasSide() && side.contains(mouseX, mouseY)) {
            side.mouseScrolled(vertical);
            return true;
        }
        return map.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return popup.keyPressed(event) || super.keyPressed(event);
    }

    @Override
    public void setFocused(GuiEventListener focused) {
        super.setFocused(focused);
        // Keyboard focus moving onto a row out of view scrolls it into view.
        if (focused instanceof AbstractWidget widget && onSide(widget) && minecraft.getLastInputType().isKeyboard()) {
            side.reveal(widget);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The flavour of a dialog opened from this screen. */
    protected static Flavour flavour() {
        return Flavour.FIELD;
    }
}
