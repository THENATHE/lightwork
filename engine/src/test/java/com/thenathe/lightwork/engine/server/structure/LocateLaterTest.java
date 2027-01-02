package com.thenathe.lightwork.engine.server.structure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocateLaterTest {
    @Test
    @DisplayName("only the plain command may answer later")
    void onlyThePlainCommand() {
        assertTrue(LocateLater.isLocateStructure("locate structure minecraft:mansion"));
        assertTrue(LocateLater.isLocateStructure("/locate structure #minecraft:village"));
        assertTrue(LocateLater.isLocateStructure("/minecraft:locate structure mansion"));
        assertFalse(LocateLater.isLocateStructure("/locate biome minecraft:plains"));
        assertFalse(LocateLater.isLocateStructure("/execute run locate structure mansion"));
        assertFalse(LocateLater.isLocateStructure("/execute store result score a b run locate structure mansion"));
        assertFalse(LocateLater.isLocateStructure("/function qa:locate"));
        assertFalse(LocateLater.isLocateStructure("/return run locate structure mansion"));
    }
}
