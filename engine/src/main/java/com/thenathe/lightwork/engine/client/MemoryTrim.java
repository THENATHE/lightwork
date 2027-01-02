package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.client.Minecraft;

/**
 * Cleans up once after a world was left or resources were loaded in the menus. Both leave a lot of memory behind that nothing
 * uses, and there the pause for it goes unnoticed. Never in a world.
 */
public final class MemoryTrim {
    private static final Counter TRIMMED = Counter.of("client.memory_trim.trimmed");
    /** Ticks in the menus before it is done, so that going straight into another world isn't held up. */
    static final int WAIT = 60;

    private boolean isDue;
    private int quietTicks;

    public void tick(Minecraft client) {
        boolean isInMenus = client.level == null && client.gui.screen() != null && client.getSingleplayerServer() == null;
        if (isTime(client.level != null || client.gui.overlay() != null, isInMenus) && StartupRows.MEMORY_TRIM.isActive()) {
            TRIMMED.add();
            System.gc();
        }
    }

    /** {@code leavesWaste} is true while something goes on that there will be something to clean up after. */
    boolean isTime(boolean leavesWaste, boolean isInMenus) {
        if (leavesWaste) {
            isDue = true;
        }
        if (leavesWaste || !isInMenus) {
            quietTicks = 0;
            return false;
        }
        if (!isDue || ++quietTicks < WAIT) {
            return false;
        }
        isDue = false;
        return true;
    }
}
