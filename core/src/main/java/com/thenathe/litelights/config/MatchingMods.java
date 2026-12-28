package com.thenathe.litelights.config;

import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Mods with the same effect as one of the rows here, mostly the ones the idea came from. While such a mod is
 * installed it has the effect to itself, and the row says so. Those that share more than a row with us, such as
 * Particle Rain, are looked for by the feature itself ({@code WeatherCompat}).
 */
public final class MatchingMods {
    private record Match(String modId, String modName, List<Option<?>> rows) {
    }

    private static final List<Match> MATCHES = List.of(
        new Match("swinginglanterns", "Swinging Lanterns", List.of(LiteLightsOptions.SWAY_LANTERNS)),
        new Match("snow", "Snow", List.of(LiteLightsOptions.SNOWY_LEAVES)),
        new Match("snowrealmagic", "Snow! Real Magic", List.of(LiteLightsOptions.SNOW_ON_BLOCKS, LiteLightsOptions.SNOW_DRIPS)),
        new Match("squall", "Squall", List.of(LiteLightsOptions.CLOUD_LIGHTNING)),
        new Match("tempestra", "Tempestra", List.of(LiteLightsOptions.BRANCHING_LIGHTNING)),
        new Match("skinlayers3d", "3D Skin Layers", List.of(LiteLightsOptions.SHAPED_PLAYER_SKINS)));

    private MatchingMods() {
    }

    /** Called once, as the client starts. */
    public static void findInstalled() {
        leaveRowsTo(FabricLoader.getInstance()::isModLoaded);
    }

    static void leaveRowsTo(Predicate<String> isInstalled) {
        for (Match match : MATCHES) {
            String handler = isInstalled.test(match.modId()) ? match.modName() : null;
            match.rows().forEach(row -> row.leaveTo(handler));
        }
    }

    /** Whether the option is on and no other mod has its effect. */
    public static boolean isOurs(BoolOption option) {
        return option.on() && !option.isLeftToAnotherMod();
    }

    public static LiteLightsOptions.SnowyLeavesLook snowyLeaves() {
        return LiteLightsOptions.SNOWY_LEAVES.isLeftToAnotherMod()
            ? LiteLightsOptions.SnowyLeavesLook.OFF : LiteLightsOptions.SNOWY_LEAVES.get();
    }
}
