package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

class NodeTableTest {
    @Test
    void whatIsBetweenTheFirstAndTheLastChangeIsSentOnce() {
        try (NodeTable table = new NodeTable(64)) {
            assertNull(table.changed());
            table.write(3, 30, 31, 32, 33);
            table.write(9, 90, 91, 92, 93);
            table.write(5, 50, 51, 52, 53);
            ByteBuffer changed = table.changed();
            assertEquals(3 * NodeTable.NODE_BYTES, table.changedAt());
            assertEquals(7 * NodeTable.NODE_BYTES, changed.remaining());
            assertEquals(30, changed.getInt(0));
            assertEquals(53, changed.getInt(2 * NodeTable.NODE_BYTES + 12));
            assertEquals(0, changed.getInt(4 * NodeTable.NODE_BYTES));
            assertEquals(92, changed.getInt(6 * NodeTable.NODE_BYTES + 8));
            table.sent();
            assertNull(table.changed());
        }
    }

    @Test
    void whatWasSentBeforeStaysInTheTable() {
        try (NodeTable table = new NodeTable(64)) {
            table.write(0, 1, 2, 3, 4);
            table.write(1, 5, 6, 7, 8);
            table.sent();
            table.write(0, 9, 2, 3, 4);
            assertEquals(0, table.changedAt());
            assertEquals(NodeTable.NODE_BYTES, table.changed().remaining());
            table.write(2, 0, 0, 0, 1);
            assertEquals(5, table.changed().getInt(NodeTable.NODE_BYTES));
        }
    }
}
