package com.thenathe.lightwork.config;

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
        new Match("swinginglanterns", "Swinging Lanterns", List.of(LightworkOptions.SWAY_LANTERNS)),
        new Match("snow", "Snow", List.of(LightworkOptions.SNOWY_LEAVES)),
        new Match("snowrealmagic", "Snow! Real Magic", List.of(LightworkOptions.SNOW_ON_BLOCKS, LightworkOptions.SNOW_DRIPS)),
        new Match("squall", "Squall", List.of(LightworkOptions.CLOUD_LIGHTNING)),
        new Match("tempestra", "Tempestra", List.of(LightworkOptions.BRANCHING_LIGHTNING)),
        new Match("skinlayers3d", "3D Skin Layers", List.of(LightworkOptions.SHAPED_PLAYER_SKINS)));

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

    public static LightworkOptions.SnowyLeavesLook snowyLeaves() {
        return LightworkOptions.SNOWY_LEAVES.isLeftToAnotherMod()
            ? LightworkOptions.SnowyLeavesLook.OFF : LightworkOptions.SNOWY_LEAVES.get();
    }
}
