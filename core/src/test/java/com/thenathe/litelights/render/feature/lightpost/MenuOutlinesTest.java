package com.thenathe.litelights.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.render.RenderSettings;
import org.junit.jupiter.api.Test;

class MenuOutlinesTest {
    private static final RenderSettings.Outlines USUAL = RenderSettings.Outlines.DEFAULTS;

    @Test
    void theUsualGlowEndsInTheGapBetweenTwoSlots() {
        float sigma = MenuOutlines.sigma(USUAL);
        assertEquals(0.75f, sigma, 1.0e-5f);
        // the items of two slots of a chest are two units apart, those of the hotbar four
        assertEquals(2, MenuOutlines.reach(sigma));
    }

    @Test
    void itGrowsWithTheOutlineInTheWorldAndWithItsOwnSize() {
        float usual = MenuOutlines.sigma(USUAL);
        assertEquals(2.0f * usual, MenuOutlines.sigma(with(2 * USUAL.size(), USUAL.diffusion(), 1.0f)), 1.0e-5f);
        assertEquals(0.5f * usual, MenuOutlines.sigma(with(USUAL.size(), USUAL.diffusion(), 0.5f)), 1.0e-5f);
        assertEquals(2.0f * usual, MenuOutlines.sigma(with(USUAL.size(), 1.0f, 1.0f)), 1.0e-5f);
    }

    @Test
    void nothingAsksForMoreRoomThanTheBlurReaches() {
        float widest = MenuOutlines.sigma(with((int) LiteLightsOptions.OUTLINE_SIZE.max(), 1.0f, (float) LiteLightsOptions.OUTLINE_MENU_SIZE.max()));
        int reach = MenuOutlines.reach(widest);
        assertTrue(reach <= MenuOutlines.MOST_REACH);
        assertTrue(reach * MenuOutlines.MOST_PIXELS_PER_UNIT <= EnchantmentOutline.MAX_TAPS);
        assertTrue(EnchantmentOutline.TAPS_PER_SIGMA * widest <= reach);
    }

    @Test
    void theThinnestStillHasAPixelOfRoom() {
        assertEquals(1, MenuOutlines.reach(MenuOutlines.sigma(with(1, 0.0f, 0.25f))));
    }

    private static RenderSettings.Outlines with(int size, float diffusion, float menuSize) {
        return new RenderSettings.Outlines(USUAL.enchantmentOutlines(), USUAL.colour(), USUAL.intensity(), size, USUAL.saturation(), diffusion,
            USUAL.wornArmour(), USUAL.hideShimmer(), USUAL.trimColours(), true, menuSize);
    }
}
