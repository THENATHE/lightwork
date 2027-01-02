package com.thenathe.panelwork.field;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.layout.MapView;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * A map's viewport: a sheet of paper in a bronze frame that can be dragged and zoomed. What is on the map is the
 * caller's: {@link Content#draw} is called clipped to the paper, with the origin at the paper's top left corner,
 * and uses the {@link MapView} to turn blocks into pixels.
 *
 * <p>Drag to move, turn the wheel to zoom at the pointer; with the keyboard focus the arrow keys move and plus and
 * minus zoom. A click that wasn't a drag is reported to {@link Content#click}.
 */
public class MapFrame extends AbstractWidget implements Themed {
    /** The sheet the map is drawn on: Milestones' paper, nine-sliced to any size. */
    public static final Identifier PAPER = Identifier.fromNamespaceAndPath("panelwork", "paper");
    /** The arrow that shows where the player stands, pointing up; 10 by 10. */
    public static final Identifier TRAVELLER = Identifier.fromNamespaceAndPath("panelwork", "traveller");
    private static final double ZOOM_STEP = 1.25;
    private static final int KEY_PAN = 16;

    /** What a map shows and what a click on it does. */
    public interface Content {
        /** Draws the map. (0, 0) is the paper's top left corner; the pointer's place on the paper is given. */
        void draw(GuiGraphicsExtractor graphics, MapView view, int mouseX, int mouseY);

        /** A click on the paper that wasn't a drag, at this place on the paper. */
        default void click(MapView view, double x, double y, boolean secondary) {
        }

        /**
         * A button going down on the paper. Answer true to take the drag that follows for something of the map's
         * own, such as stretching a selection: the map then stays where it is, {@link #drag} is told of every
         * move and {@link #release} of the end, and no click is reported.
         */
        default boolean press(MapView view, double x, double y, boolean secondary) {
            return false;
        }

        /** The pointer moved to this place on the paper during a drag that {@link #press} took. */
        default void drag(MapView view, double x, double y) {
        }

        /** The end of a drag that {@link #press} took. */
        default void release(MapView view, double x, double y) {
        }
    }

    private final MapView view = new MapView();
    private final Content content;
    protected Palette palette = Palette.FIELD;
    private boolean hasDragged;
    private boolean contentDrags;
    private boolean scaleBar = true;

    public MapFrame(int x, int y, int w, int h, Component name, Content content) {
        super(x, y, w, h, name);
        this.content = content;
        view.resize(w - 2 * Surfaces.FRAME, h - 2 * Surfaces.FRAME);
    }

    public MapFrame flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    /** Whether a bar at the bottom left says how many blocks a stretch of the map is. On unless turned off. */
    public MapFrame scaleBar(boolean shown) {
        this.scaleBar = shown;
        return this;
    }

    public MapView view() {
        return view;
    }

    @Override
    public void setSize(int width, int height) {
        super.setSize(width, height);
        view.resize(width - 2 * Surfaces.FRAME, height - 2 * Surfaces.FRAME);
    }

    private int paperX() {
        return getX() + Surfaces.FRAME;
    }

    private int paperY() {
        return getY() + Surfaces.FRAME;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        int paperW = width - 2 * Surfaces.FRAME;
        int paperH = height - 2 * Surfaces.FRAME;
        graphics.blitSprite(GuiPipeline.TEXTURED, PAPER, paperX(), paperY(), paperW, paperH);
        if (isHovered()) {
            // What is drawn on the map may ask for another cursor after this, over something that can be clicked.
            graphics.requestCursor(CursorTypes.RESIZE_ALL);
        }
        graphics.enableScissor(paperX(), paperY(), paperX() + paperW, paperY() + paperH);
        graphics.pose().pushMatrix();
        graphics.pose().translate(paperX(), paperY());
        content.draw(graphics, view, graphics.mouseX() - paperX(), graphics.mouseY() - paperY());
        if (scaleBar) {
            drawScaleBar(graphics, paperH);
        }
        graphics.pose().popMatrix();
        graphics.disableScissor();
        Surfaces.frame(graphics, palette, getX(), getY(), width, height);
        if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
            Surfaces.ring(graphics, getX() - 1, getY() - 1, width + 2, height + 2, palette.accentHot);
        }
    }

    private void drawScaleBar(GuiGraphicsExtractor graphics, int paperH) {
        Font font = Minecraft.getInstance().font;
        int blocks = view.roundBlocks(40);
        int length = (int) Math.round(blocks / view.blocksPerPixel());
        String text = Component.translatable("panelwork.map.blocks", blocks).getString();
        int left = 6;
        int bottom = paperH - 7;
        graphics.fill(left - 2, bottom - 11, left + Math.max(length, font.width(text)) + 3, bottom + 3, palette.paperLabel);
        graphics.fill(left, bottom, left + length, bottom + 1, palette.ink);
        graphics.text(font, text, left, bottom - 9, palette.ink, false);
    }

    /** Draws the traveller's arrow at a block, turned to where the player looks. Call it from {@link Content#draw}. */
    public static void drawTraveller(GuiGraphicsExtractor graphics, MapView view, double blockX, double blockZ, float yaw) {
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) view.pixelX(blockX), (float) view.pixelY(blockZ));
        graphics.pose().rotate((float) Math.toRadians(yaw + 180));
        graphics.blitSprite(GuiPipeline.TEXTURED, TRAVELLER, -5, -5, 10, 10);
        graphics.pose().popMatrix();
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        hasDragged = false;
        contentDrags = content.press(view, event.x() - paperX(), event.y() - paperY(), event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
    }

    @Override
    protected boolean isValidClickButton(net.minecraft.client.input.MouseButtonInfo buttonInfo) {
        return buttonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT || buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT;
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        hasDragged = true;
        if (contentDrags) {
            content.drag(view, event.x() - paperX(), event.y() - paperY());
        } else {
            view.pan(dx, dy);
        }
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        if (contentDrags) {
            contentDrags = false;
            content.release(view, event.x() - paperX(), event.y() - paperY());
        } else if (!hasDragged) {
            content.click(view, event.x() - paperX(), event.y() - paperY(), event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }
        view.zoomAt(mouseX - paperX(), mouseY - paperY(), Math.pow(ZOOM_STEP, -vertical));
        return true;
    }

    /** Comes closer (a factor under 1) or goes further, around the middle of the map. */
    public void zoom(double factor) {
        view.setBlocksPerPixel(view.blocksPerPixel() * factor);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!isFocused()) {
            return false;
        }
        switch (event.key()) {
            case InputConstants.KEY_LEFT -> view.pan(KEY_PAN, 0);
            case InputConstants.KEY_RIGHT -> view.pan(-KEY_PAN, 0);
            case InputConstants.KEY_UP -> view.pan(0, KEY_PAN);
            case InputConstants.KEY_DOWN -> view.pan(0, -KEY_PAN);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Plus and minus zoom by what they type, so the keys beside the letters and those of the number pad both do. */
    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!isFocused()) {
            return false;
        }
        switch (event.codepoint()) {
            case '+', '=' -> zoom(1 / ZOOM_STEP);
            case '-' -> zoom(ZOOM_STEP);
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public void playDownSound(net.minecraft.client.sounds.SoundManager soundManager) {
        // dragging a map makes no click
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
        output.add(NarratedElementType.USAGE, Component.translatable("panelwork.narrate.map"));
    }
}
