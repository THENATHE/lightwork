package com.thenathe.lightwork.engine.network.client;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.mixin.client.network.LightEngineAccessor;
import com.thenathe.lightwork.engine.mixin.client.network.LightStorageAccessor;
import com.thenathe.lightwork.engine.network.NetworkRows;
import java.util.Arrays;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;

/**
 * Whether the light a server sent for a section is what the section already has. The game works light out itself as
 * blocks change, and the server's version of the same change arrives a moment later, usually no different.
 */
public final class SameLight {
    private static final Counter SKIPPED = Counter.of("network.light_same_skip.skipped");
    private static final Counter TAKEN = Counter.of("network.light_same_skip.taken");

    private SameLight() {
    }

    public static boolean isKnown(LevelLightEngine lightEngine, LightLayer layer, SectionPos section, DataLayer arrived) {
        if (!NetworkRows.LIGHT_SAME_SKIP.isActive() || !(lightEngine.getLayerListener(layer) instanceof LightEngine<?, ?> engine)) {
            return false;
        }
        LightStorageAccessor storage = (LightStorageAccessor) ((LightEngineAccessor) engine).lightwork$storage();
        long key = section.asLong();
        // without a state the section is about to be dropped, and its light with it
        boolean isKnown = storage.lightwork$sectionStates().containsKey(key) && !storage.lightwork$queuedSections().containsKey(key)
                && isSame(storage.lightwork$getDataLayer(key, true), arrived);
        (isKnown ? SKIPPED : TAKEN).add();
        return isKnown;
    }

    static boolean isSame(DataLayer present, DataLayer arrived) {
        if (present == null) {
            return false;
        }
        if (present.isDefinitelyHomogenous() && arrived.isDefinitelyHomogenous()) {
            return present.get(0, 0, 0) == arrived.get(0, 0, 0);
        }
        return present.isDefinitelyHomogenous() ? isFilled(arrived.getData(), present.get(0, 0, 0))
                : arrived.isDefinitelyHomogenous() ? isFilled(present.getData(), arrived.get(0, 0, 0))
                : Arrays.equals(present.getData(), arrived.getData());
    }

    private static boolean isFilled(byte[] light, int level) {
        byte both = (byte) (level << 4 | level);
        for (byte two : light) {
            if (two != both) {
                return false;
            }
        }
        return true;
    }
}
