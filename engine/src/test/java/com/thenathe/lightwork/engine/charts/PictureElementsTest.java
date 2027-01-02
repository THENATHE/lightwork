package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

class PictureElementsTest {
    private final PictureElements elements = new PictureElements();

    private void add(int left, int top, int right, int bottom) {
        elements.addGuiElement(new ColoredRectangleRenderState(GuiPipeline.DEFAULT, TextureSetup.noTexture(), new Matrix3x2f(), left, top, right, bottom,
                -1, -1, null));
    }

    @Test
    void keepsTheEmptyMiddleOut() {
        elements.begin(400, 200);
        add(2, 2, 100, 50);
        add(300, 10, 398, 190);
        assertEquals(List.of(new ScreenRectangle(0, 0, 102, 52), new ScreenRectangle(298, 8, 102, 184)), elements.covered());
    }

    @Test
    void whatCrossesTheMiddleIsSplitThere() {
        elements.begin(400, 200);
        add(150, 20, 250, 40);
        assertEquals(List.of(new ScreenRectangle(148, 18, 52, 24), new ScreenRectangle(200, 18, 52, 24)), elements.covered());
    }

    @Test
    void nothingDrawnCoversNothing() {
        elements.begin(400, 200);
        assertEquals(List.of(), elements.covered());
    }
}
