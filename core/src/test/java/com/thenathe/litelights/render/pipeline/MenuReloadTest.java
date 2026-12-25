package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MenuReloadTest {
    private final MenuReload reload = new MenuReload();
    private boolean areTexturesOutdated;
    private boolean isFontOutdated;

    MenuReloadTest() {
        reload.watch(() -> areTexturesOutdated);
        reload.watch(() -> isFontOutdated);
    }

    @Test
    @DisplayName("several changes make one reload, once the settings are closed")
    void reloadsOnce() {
        areTexturesOutdated = true;
        reload.changed(true);
        isFontOutdated = true;
        reload.changed(true);
        assertFalse(reload.takeReload(false, false), "the settings are still open");
        assertTrue(reload.takeReload(true, false));
        assertFalse(reload.takeReload(true, false));
    }

    @Test
    @DisplayName("a change that was taken back reloads nothing")
    void ignoresWhatWasTakenBack() {
        areTexturesOutdated = true;
        reload.changed(true);
        areTexturesOutdated = false;
        reload.changed(true);
        assertFalse(reload.takeReload(true, false));
    }

    @Test
    @DisplayName("nothing reloads without a change in a menu")
    void needsAChangeInAMenu() {
        assertFalse(reload.takeReload(true, false));
        areTexturesOutdated = true;
        assertFalse(reload.takeReload(true, false));
        reload.changed(false);
        assertFalse(reload.takeReload(true, false));
    }

    @Test
    @DisplayName("a reload that is under way is waited for, and is enough if it read the new values")
    void waitsForAnotherReload() {
        areTexturesOutdated = true;
        reload.changed(true);
        assertFalse(reload.takeReload(true, true));
        areTexturesOutdated = false;
        assertFalse(reload.takeReload(true, false));
    }
}
