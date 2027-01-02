package com.thenathe.lightwork.config;

import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/** A mod some settings do nothing without, and what their rows say while it is missing. */
public enum RequiredMod {
    SODIUM("sodium", false),
    SCALABLELUX("scalablelux", false),
    LAMB_DYNAMIC_LIGHTS("lambdynlights", true),
    MILESTONES("milestones", true);

    private static final Predicate<String> LOADER = id -> FabricLoader.getInstance().isModLoaded(id);
    private static volatile Predicate<String> isInstalled = LOADER;

    private final String modId;
    private final boolean hidesRows;
    private volatile @Nullable String unusable;

    RequiredMod(String modId, boolean hidesRows) {
        this.modId = modId;
        this.hidesRows = hidesRows;
    }

    public String modId() {
        return modId;
    }

    /** The one with this mod id, for modules that name it ({@code ModuleSettings.SettingRow.needsMod}). */
    public static RequiredMod of(String modId) {
        for (RequiredMod mod : values()) {
            if (mod.modId.equals(modId)) {
                return mod;
            }
        }
        throw new IllegalArgumentException("No row says what it needs " + modId + " for yet");
    }

    /** Whether it is there, in a version that can be used. */
    public boolean installed() {
        return unusable == null && isInstalled.test(modId);
    }

    /** For a mod that is there but not as it is needed; {@code reason} is what its rows say then. */
    void markUnusable(@Nullable String reason) {
        unusable = reason;
    }

    /** Whether rows that need it are left off their page without it, instead of listed with the reason. */
    public boolean hidesRows() {
        return hidesRows;
    }

    /** The translation key of "Needs Sodium.", or why it can't be used as it is. */
    public String reasonKey() {
        String reason = unusable;
        return reason != null ? reason : "lightwork.unavailable.needs_" + modId;
    }

    /** For tests: pretends these mods are installed or not. Null asks the loader again. */
    static void pretend(Predicate<String> installed) {
        isInstalled = installed == null ? LOADER : installed;
    }
}
