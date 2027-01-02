package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SignLinesTest {
    @Test
    @DisplayName("a line is empty only if it has no character at all")
    void emptyLines() {
        assertTrue(SignLines.isEmpty(FormattedCharSequence.EMPTY));
        assertTrue(SignLines.isEmpty(FormattedCharSequence.forward("", Style.EMPTY)));
        assertTrue(SignLines.isEmpty(FormattedCharSequence.composite(FormattedCharSequence.EMPTY, FormattedCharSequence.forward("", Style.EMPTY))));
        assertFalse(SignLines.isEmpty(FormattedCharSequence.forward(" ", Style.EMPTY)));
        assertFalse(SignLines.isEmpty(FormattedCharSequence.composite(FormattedCharSequence.EMPTY, FormattedCharSequence.forward("a", Style.EMPTY))));
    }

    @Test
    @DisplayName("the check goes through the whole line")
    void counts() {
        assertEquals(0, SignLines.countCharacters(FormattedCharSequence.EMPTY));
        assertEquals(5, SignLines.countCharacters(FormattedCharSequence.forward("Hello", Style.EMPTY)));
    }
}
