package com.thenathe.panelwork;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.layout.TextItems;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextItemsTest {
    private static final List<String> ITEMS = List.of("minecraft:village_plains", "#minecraft:mineshaft");

    @Test
    void addingPutsTheStrippedTextAtTheEnd() {
        assertEquals(List.of("minecraft:village_plains", "#minecraft:mineshaft", "mymod:*"), TextItems.added(ITEMS, "  mymod:* "));
    }

    @Test
    void blankTextAndTextAlreadyThereAddNothing() {
        assertSame(ITEMS, TextItems.added(ITEMS, "   "));
        assertSame(ITEMS, TextItems.added(ITEMS, "#minecraft:mineshaft"));
    }

    @Test
    void typingOverAnEntryKeepsItsPlace() {
        assertEquals(List.of("mymod:fort", "#minecraft:mineshaft"), TextItems.replaced(ITEMS, 0, "mymod:fort"));
        assertSame(ITEMS, TextItems.replaced(ITEMS, 0, " minecraft:village_plains "));
    }

    @Test
    void emptyingAnEntryOrRepeatingAnotherTakesItOut() {
        assertEquals(List.of("#minecraft:mineshaft"), TextItems.replaced(ITEMS, 0, ""));
        assertEquals(List.of("minecraft:village_plains"), TextItems.replaced(ITEMS, 1, "minecraft:village_plains"));
    }

    @Test
    void removingOutsideTheListChangesNothing() {
        assertEquals(List.of("minecraft:village_plains"), TextItems.removed(ITEMS, 1));
        assertSame(ITEMS, TextItems.removed(ITEMS, 2));
        assertSame(ITEMS, TextItems.replaced(ITEMS, -1, "x"));
    }

    @Test
    void theFieldEndsWhereEveryControlEnds() {
        assertEquals(new RowColumns(300).controlEndDx(), TextItems.fieldW(300));
        assertEquals(300 - RowColumns.RESET - 4, TextItems.fieldW(300));
    }

    @Test
    void theGivenListIsLeftAlone() {
        TextItems.added(ITEMS, "mymod:*");
        TextItems.removed(ITEMS, 0);
        assertEquals(2, ITEMS.size());
    }
}
