package com.thenathe.litelights.render.hdr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

class EncoderCheckTest {
    private final EncoderCheck check = new EncoderCheck();
    private int asked;

    private boolean compile(boolean succeeds) {
        asked++;
        return succeeds;
    }

    /** The game's first frame, before any resource is loaded: asking for the shader there is what crashed. */
    @Test
    void nothingIsCompiledBeforeTheFirstLoad() {
        assertFalse(check.hasShaders());
        assertFalse(check.works(() -> fail("asked for a shader that can't be there yet")));
        assertFalse(check.isBroken(), "too early isn't broken");
    }

    @Test
    void itComesOnAfterTheFirstLoad() {
        assertFalse(check.works(() -> compile(true)));
        check.shadersLoaded();
        assertTrue(check.hasShaders());
        assertTrue(check.works(() -> compile(true)));
        assertTrue(check.works(() -> compile(true)));
        assertEquals(1, asked, "compiled once, not every frame");
    }

    @Test
    void aBrokenShaderIsTriedOnceUntilTheNextReload() {
        check.shadersLoaded();
        assertFalse(check.works(() -> compile(false)));
        assertFalse(check.works(() -> compile(true)));
        assertEquals(1, asked);
        assertTrue(check.isBroken());

        check.shadersLoaded();
        assertFalse(check.isBroken());
        assertTrue(check.works(() -> compile(true)));
    }

    @Test
    void aReloadCanBreakIt() {
        check.shadersLoaded();
        assertTrue(check.works(() -> compile(true)));
        check.shadersLoaded();
        assertFalse(check.works(() -> compile(false)));
    }

    @Test
    void failingWhileDrawingTurnsItOff() {
        check.shadersLoaded();
        assertTrue(check.works(() -> compile(true)));
        check.failed();
        assertFalse(check.works(() -> compile(true)));
        assertTrue(check.isBroken());
    }
}
