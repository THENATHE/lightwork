package com.thenathe.panelwork;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.PixelGlyph;
import com.thenathe.panelwork.draw.TopicGlyphs;
import com.thenathe.panelwork.layout.MapView;
import com.thenathe.panelwork.layout.Steps;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Tokens;
import com.thenathe.panelwork.widget.CycleButton;
import org.junit.jupiter.api.Test;

class ValuesTest {
    @Test
    void shadeMovesTowardWhiteOrBlackAndKeepsAlpha() {
        assertEquals(0x80808080, Colours.shade(0x80000000, 0.5F));
        assertEquals(0xFF000000, Colours.shade(0xFF336699, -1F));
        assertEquals(0xFFFFFFFF, Colours.shade(0xFF336699, 1F));
        assertEquals(0xFF336699, Colours.shade(0xFF336699, 0F));
        assertEquals(0xC0404040, Colours.shade(0xC0808080, -0.5F));
    }

    @Test
    void withAlphaReplacesOnlyAlpha() {
        assertEquals(0x40336699, Colours.withAlpha(0xFF336699, 0x40));
    }

    @Test
    void lightColoursTakeDarkText() {
        assertTrue(Colours.isLight(0xFFE8C83D));
        assertTrue(Colours.isLight(0xFFF1E8D8));
        assertFalse(Colours.isLight(0xFF3F7FC8));
        assertFalse(Colours.isLight(0xFF000000));
    }

    @Test
    void panelPaletteIsTheTokens() {
        assertEquals(Tokens.PANEL, Palette.PANEL.panel);
        assertEquals(Tokens.PANEL_EDGE, Palette.PANEL.panelEdge);
        assertEquals(Tokens.TITLE, Palette.PANEL.title);
        assertEquals(Tokens.TEXT_DIM, Palette.PANEL.textDim);
        assertEquals(Tokens.RAISED, Palette.PANEL.raised);
    }

    @Test
    void fieldPaletteKeepsLightworksAccentAndText() {
        assertEquals(Palette.PANEL.accent, Palette.FIELD.accent);
        assertEquals(Palette.PANEL.text, Palette.FIELD.text);
        assertEquals(Palette.PANEL.well, Palette.FIELD.well);
        assertTrue(Palette.FIELD.panelEdge != Palette.PANEL.panelEdge);
    }

    @Test
    void stepsSnapAndStayInsideTheLimits() {
        assertEquals(0.5, Steps.share(0, 100, 50));
        assertEquals(0, Steps.share(7, 7, 7));
        assertEquals(50, Steps.valueAt(0, 100, 5, 0.52));
        assertEquals(55, Steps.valueAt(0, 100, 5, 0.53));
        assertEquals(90, Steps.valueAt(0, 100, 30, 1.0));
        assertEquals(2, Steps.valueAt(2, 32, 1, 0));
        assertEquals(32, Steps.moved(2, 32, 4, 30, 1));
        assertEquals(2, Steps.moved(2, 32, 4, 3, -1));
        assertEquals(14, Steps.moved(2, 32, 4, 6, 2));
        assertEquals(Integer.MAX_VALUE, Steps.moved(0, Integer.MAX_VALUE, 1000, Integer.MAX_VALUE - 1, 1));
    }

    @Test
    void handleRunsBetweenTheTracksEdges() {
        assertEquals(1, Steps.handleOffset(0, 100, 6));
        assertEquals(93, Steps.handleOffset(1, 100, 6));
        assertEquals(47, Steps.handleOffset(0.5, 100, 6));
    }

    @Test
    void pixelGlyphReadsItsRows() {
        PixelGlyph glyph = new PixelGlyph(
                "#..",
                ".#.",
                "..#",
                "###");
        assertEquals(3, glyph.width());
        assertEquals(4, glyph.height());
        assertTrue(glyph.isLit(0, 0));
        assertFalse(glyph.isLit(1, 0));
        assertTrue(glyph.isLit(1, 3));
        for (Glyphs glyph2 : Glyphs.values()) {
            assertTrue(glyph2.width() > 0 && glyph2.width() <= 12 && glyph2.height() <= 12, glyph2.name());
        }
    }

    @Test
    void cycleWrapsBothWays() {
        assertEquals(1, CycleButton.next(0, 3, 1));
        assertEquals(0, CycleButton.next(2, 3, 1));
        assertEquals(2, CycleButton.next(0, 3, -1));
        assertEquals(0, CycleButton.next(0, 1, 1));
    }

    private static MapView view() {
        MapView view = new MapView();
        view.resize(200, 100);
        return view;
    }

    @Test
    void mapTurnsBlocksIntoPixelsAndBack() {
        MapView view = view();
        view.lookAt(1000, -500);
        view.setBlocksPerPixel(2);
        assertEquals(100, view.pixelX(1000));
        assertEquals(50, view.pixelY(-500));
        assertEquals(150, view.pixelX(1100));
        assertEquals(1100, view.blockX(150));
        assertEquals(-600, view.blockZ(0));
    }

    @Test
    void mapPanFollowsThePointer() {
        MapView view = view();
        view.setBlocksPerPixel(2);
        double before = view.pixelX(40);
        view.pan(10, -5);
        assertEquals(before + 10, view.pixelX(40));
        assertEquals(10, view.centreZ());
    }

    @Test
    void mapZoomKeepsTheBlockUnderThePointer() {
        MapView view = view();
        view.lookAt(300, 300);
        double blockX = view.blockX(170);
        double blockZ = view.blockZ(20);
        view.zoomAt(170, 20, 0.5);
        assertEquals(0.5, view.blocksPerPixel());
        assertEquals(blockX, view.blockX(170), 1e-9);
        assertEquals(blockZ, view.blockZ(20), 1e-9);
    }

    @Test
    void mapZoomStopsAtItsLimits() {
        MapView view = view();
        view.limits(0.5, 8);
        view.setBlocksPerPixel(100);
        assertEquals(8, view.blocksPerPixel());
        view.zoomAt(0, 0, 0.001);
        assertEquals(0.5, view.blocksPerPixel());
    }

    @Test
    void mapFitShowsTheWholeRectangle() {
        MapView view = view();
        view.fit(-100, -100, 300, 100, 10);
        assertEquals(100, view.centreX());
        assertEquals(0, view.centreZ());
        assertEquals(2.5, view.blocksPerPixel());
        assertTrue(view.isInView(-100, -100, 0));
        assertTrue(view.isInView(299, 99, 0));
        assertFalse(view.isInView(600, 0, 8));
    }

    @Test
    void scaleBarUsesRoundNumbers() {
        MapView view = view();
        assertEquals(50, view.roundBlocks(40));
        view.setBlocksPerPixel(4);
        assertEquals(200, view.roundBlocks(40));
        view.setBlocksPerPixel(0.25);
        assertEquals(10, view.roundBlocks(40));
    }

    @Test
    void topicGlyphsFitATab() {
        for (TopicGlyphs glyph : TopicGlyphs.values()) {
            assertTrue(glyph.width() <= 11 && glyph.height() <= 11, glyph + " is larger than a tab's room");
        }
    }
}
