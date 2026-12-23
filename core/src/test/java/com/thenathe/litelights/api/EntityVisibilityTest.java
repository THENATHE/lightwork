package com.thenathe.litelights.api;

import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityVisibilityTest {
    @AfterEach
    void forget() {
        EntityVisibility.forget();
    }

    @Test
    void nothingIsHiddenUntilSomeoneSaysSo() {
        assertFalse(EntityVisibility.isHidden(4));
    }

    @Test
    void oneReasonIsEnough() {
        EntityVisibility.hideBy(Set.of(4)::contains);
        EntityVisibility.hideBy(Set.of(7)::contains);
        assertTrue(EntityVisibility.isHidden(4));
        assertTrue(EntityVisibility.isHidden(7));
        assertFalse(EntityVisibility.isHidden(5));
    }
}
