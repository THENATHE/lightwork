package com.thenathe.lightwork.engine.charts;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

/**
 * What the debug screen draws, and which part of the screen it covers. That is kept for the left and the right half on their
 * own, as there is mostly nothing in the middle.
 */
final class PictureElements extends GuiRenderState {
    /** For what a letter has around it, such as its shadow. */
    private static final int MARGIN = 2;

    private final Area left = new Area();
    private final Area right = new Area();
    private int width;
    private int height;

    private static final class Area {
        private int left;
        private int top;
        private int right;
        private int bottom;

        private void clear() {
            left = Integer.MAX_VALUE;
            top = Integer.MAX_VALUE;
            right = Integer.MIN_VALUE;
            bottom = Integer.MIN_VALUE;
        }

        /** Grows by the part of it between these two. */
        private void add(ScreenRectangle bounds, int from, int to) {
            int newLeft = Math.max(bounds.left() - MARGIN, from);
            int newRight = Math.min(bounds.right() + MARGIN, to);
            if (newLeft < newRight) {
                left = Math.min(left, newLeft);
                right = Math.max(right, newRight);
                top = Math.min(top, bounds.top() - MARGIN);
                bottom = Math.max(bottom, bounds.bottom() + MARGIN);
            }
        }
    }

    void begin(int newWidth, int newHeight) {
        width = newWidth;
        height = newHeight;
        left.clear();
        right.clear();
    }

    /** At most two rectangles that don't overlap. */
    List<ScreenRectangle> covered() {
        List<ScreenRectangle> areas = new ArrayList<>(2);
        for (Area area : List.of(left, right)) {
            int top = Math.max(area.top, 0);
            int bottom = Math.min(area.bottom, height);
            if (area.left < area.right && top < bottom) {
                areas.add(new ScreenRectangle(area.left, top, area.right - area.left, bottom - top));
            }
        }
        return List.copyOf(areas);
    }

    private void note(ScreenArea element) {
        ScreenRectangle bounds = element.bounds();
        if (bounds != null) {
            int middle = width / 2;
            left.add(bounds, 0, middle);
            right.add(bounds, middle, width);
        }
    }

    @Override
    public void addGuiElement(GuiElementRenderState element) {
        note(element);
        super.addGuiElement(element);
    }

    @Override
    public void addText(GuiTextRenderState text) {
        note(text);
        super.addText(text);
    }

    @Override
    public void addItem(GuiItemRenderState item) {
        note(item);
        super.addItem(item);
    }

    @Override
    public void addPicturesInPictureState(PictureInPictureRenderState picture) {
        note(picture);
        super.addPicturesInPictureState(picture);
    }
}
