package com.thenathe.lightwork.engine.core;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One mod that an optimization gives way to, found by its id and, where that says too little, by its lowest version and a
 * {@link Probe}. Never by an exact version.
 *
 * <p>On a row with Automatic the player's On comes first, unless the rule is {@link #always}. A row with a plain switch
 * always gives way, as its On is no answer to the other mod.
 *
 * @param clash why the two can't run together, or null when the other mod just does the same job
 */
public record StandDown(String modId, String modName, @Nullable String lowestVersion, @Nullable Probe probe, boolean isAlways,
                        @Nullable String clash) {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");

    /** The mod does the job itself. */
    public static StandDown to(String modId, String modName) {
        return new StandDown(modId, modName, null, null, false, null);
    }

    /** The mod does something else that the optimization would break. {@code reason} is shown to the player. */
    public static StandDown clashesWith(String modId, String modName, String reason) {
        return new StandDown(modId, modName, null, null, true, reason);
    }

    public StandDown atLeast(String version) {
        return new StandDown(modId, modName, version, probe, isAlways, clash);
    }

    public StandDown when(Probe condition) {
        return new StandDown(modId, modName, lowestVersion, probe == null ? condition : probe.and(condition), isAlways, clash);
    }

    /** Also when the player picks On. */
    public StandDown always() {
        return new StandDown(modId, modName, lowestVersion, probe, true, clash);
    }

    boolean applies(InstalledMods mods) {
        if (!mods.isInstalled(modId)) {
            return false;
        }
        try {
            return (lowestVersion == null || mods.isAtLeast(modId, lowestVersion)) && (probe == null || probe.holds(mods));
        } catch (Exception problem) {
            // doing the job twice can do harm, and leaving it to the other mod can't
            LOGGER.warn("Couldn't tell what {} does, leaving it the job: {}", modName, problem.toString());
            return true;
        }
    }
}
