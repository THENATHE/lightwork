package com.thenathe.litelights.gui;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The mods LiteLights works with, recommends, leaves a part of its work to or can't run beside, for the About page's
 * status overview. Each is found by its Fabric mod id (checked against the released jars); what LiteLights
 * does with it is the translation of {@code litelights.about.mod.<key>}, and a mod that isn't
 * installed links to its Modrinth page when it has one, or else to the page given in full.
 */
public final class ModStatus {
    public enum Group { RECOMMENDED, WORKS_WITH, SAME_JOB, NOT_COMPATIBLE }

    /**
     * {@code modrinthSlug} is null for the incompatible mods; a mod that isn't on Modrinth gives its
     * page's whole address there instead (Weather Glass, on CurseForge only, and the owner's own mods).
     */
    public record Mod(String key, String name, String modId, Group group, String modrinthSlug) {
        public String whatKey() {
            return "litelights.about.mod." + key;
        }

        public String link() {
            if (modrinthSlug == null) {
                return null;
            }
            return modrinthSlug.startsWith("https://") ? modrinthSlug : "https://modrinth.com/mod/" + modrinthSlug;
        }

        /** The installed version, or empty when the mod isn't loaded. */
        public Optional<String> installedVersion() {
            return FabricLoader.getInstance().getModContainer(modId)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString());
        }
    }

    public static final List<Mod> MODS = List.of(
            new Mod("sodium", "Sodium", "sodium", Group.RECOMMENDED, "sodium"),
            new Mod("lambdynamiclights", "LambDynamicLights", "lambdynlights", Group.RECOMMENDED, "lambdynamiclights"),
            new Mod("lambdabettergrass", "LambdaBetterGrass", "lambdabettergrass", Group.RECOMMENDED, "lambdabettergrass"),
            new Mod("continuity", "Continuity", "continuity", Group.RECOMMENDED, "continuity"),
            new Mod("visuality", "Visuality", "visuality", Group.RECOMMENDED, "visuality"),
            new Mod("subtle_effects", "Subtle Effects", "subtle_effects", Group.RECOMMENDED, "subtle-effects"),
            new Mod("modmenu", "Mod Menu", "modmenu", Group.RECOMMENDED, "modmenu"),
            new Mod("particle_rain", "Particle Rain", "particlerain", Group.WORKS_WITH, "particle-rain"),
            new Mod("immersive_storms", "Immersive Storms", "immersive-storms", Group.WORKS_WITH, "immersive-storms"),
            new Mod("weather_glass", "Weather Glass", "weatherglass", Group.WORKS_WITH,
                    "https://www.curseforge.com/minecraft/mc-mods/weather-glass"),
            new Mod("wakes", "Wakes", "wakes", Group.WORKS_WITH, "wakes"),
            new Mod("big_water", "Big Water", "bigwater", Group.WORKS_WITH, "big-water"),
            new Mod("streams_reflowing", "Streams Reflowing", "streamsreflowing", Group.WORKS_WITH, "streams-reflowing"),
            new Mod("punchy", "Punchy!", "punchy", Group.WORKS_WITH, "punchy-fpa"),
            new Mod("sodium_extra", "Sodium Extra", "sodium-extra", Group.WORKS_WITH, "sodium-extra"),
            new Mod("reeses_sodium_options", "Reese's Sodium Options", "reeses-sodium-options", Group.WORKS_WITH, "reeses-sodium-options"),
            new Mod("lithium", "Lithium", "lithium", Group.WORKS_WITH, "lithium"),
            new Mod("krypton", "Krypton", "krypton", Group.WORKS_WITH, "krypton"),
            new Mod("scalablelux", "ScalableLux", "scalablelux", Group.WORKS_WITH, "scalablelux"),
            new Mod("better_block_entities", "Better Block Entities", "betterblockentities", Group.WORKS_WITH, "better-block-entities"),
            new Mod("ferritecore", "FerriteCore", "ferritecore", Group.WORKS_WITH, "ferrite-core"),
            new Mod("c2me", "Concurrent Chunk Management Engine (C2ME)", "c2me", Group.WORKS_WITH, "c2me-fabric"),
            new Mod("entity_culling", "Entity Culling", "entityculling", Group.WORKS_WITH, "entityculling"),
            new Mod("joinery", "Joinery", "joinery", Group.WORKS_WITH, "https://github.com/THENATHE/joinery"),
            new Mod("vanilla_plus_features", "Vanilla+ Features", "vanilla_plus_features", Group.WORKS_WITH,
                    "https://github.com/THENATHE/vanilla-plus-features"),
            new Mod("afterburner", "Afterburner", "afterburner", Group.SAME_JOB, "afterburner"),
            new Mod("bad_optimizations", "BadOptimizations", "badoptimizations", Group.SAME_JOB, "badoptimizations"),
            new Mod("bellows", "Bellows", "bellows", Group.SAME_JOB, "smithed-bellows"),
            new Mod("blindspot", "Blindspot", "blindspot", Group.SAME_JOB, "blindspot"),
            new Mod("immediately_fast", "ImmediatelyFast", "immediatelyfast", Group.SAME_JOB, "immediatelyfast"),
            new Mod("more_culling", "More Culling", "moreculling", Group.SAME_JOB, "moreculling"),
            new Mod("polydium", "Polydium", "polydium", Group.SAME_JOB, "polydium"),
            new Mod("falling_leaves", "Falling Leaves", "fallingleaves", Group.SAME_JOB, "fallingleaves"),
            new Mod("snow", "Snow", "snow", Group.SAME_JOB, "snow"),
            new Mod("snow_real_magic", "Snow! Real Magic", "snowrealmagic", Group.SAME_JOB, "snow-real-magic"),
            new Mod("squall", "Squall", "squall", Group.SAME_JOB, "squall"),
            new Mod("skin_layers_3d", "3D Skin Layers", "skinlayers3d", Group.SAME_JOB, "3dskinlayers"),
            new Mod("swinging_lanterns", "Swinging Lanterns", "swinginglanterns", Group.SAME_JOB, "swinging-lanterns"),
            new Mod("iris", "Iris", "iris", Group.NOT_COMPATIBLE, null),
            new Mod("opal", "Opal Shaders", "opal", Group.NOT_COMPATIBLE, null),
            new Mod("vectors", "Vectors", "vectors", Group.NOT_COMPATIBLE, null),
            new Mod("sodium_leaf_culling", "Sodium Leaf Culling", "sodium_leaf_culling", Group.NOT_COMPATIBLE, null),
            new Mod("sodium_density_culling", "Sodium Density Culling", "sodium_density_culling", Group.NOT_COMPATIBLE, null),
            new Mod("dynamic_overlays", "Dynamic Overlays", "dynamic_overlays", Group.NOT_COMPATIBLE, null),
            // Support for both was dropped in 1.0.8 (an internal note: their cards only say what LiteLights
            // does while either is installed); LiteLights steps aside for them.
            new Mod("voxy", "Voxy", "voxy", Group.NOT_COMPATIBLE, null),
            new Mod("distanthorizons", "Distant Horizons", "distanthorizons", Group.NOT_COMPATIBLE, null));

    /** Who made the recommended mods that aren't among the credited projects, by {@link Mod#key}. */
    private static final Map<String, String> AUTHORS = Map.of("sodium", "CaffeineMC", "modmenu", "Prospector and TerraformersMC");

    private ModStatus() {
    }

    /** What the heart on the mod's card says: its author and, for a credited project, what for. Null for no heart. */
    static @Nullable Component credit(Mod mod) {
        if (AUTHORS.containsKey(mod.key())) {
            return Component.translatable("litelights.about.credit", AUTHORS.get(mod.key()));
        }
        for (Credits.Project project : Credits.PROJECTS) {
            if (mod.group() == Group.RECOMMENDED && project.key().equals(mod.key())) {
                return Component.translatable("litelights.about.credit", project.author())
                        .append("\n").append(Component.translatable(project.usedKey()));
            }
        }
        return null;
    }

    /** "3 of 7 installed", counting the recommended mods. */
    static Component recommendedInstalled() {
        List<Mod> recommended = inGroup(Group.RECOMMENDED);
        long installed = recommended.stream().filter(mod -> mod.installedVersion().isPresent()).count();
        return Component.translatable("litelights.recommended_mods.installed", installed, recommended.size());
    }

    public static List<Mod> inGroup(Group group) {
        return MODS.stream().filter(mod -> mod.group() == group).toList();
    }

    /** The card heading: the name in bold, then the status in its colour. */
    static Component heading(Mod mod) {
        Optional<String> version = mod.installedVersion();
        Component status;
        int colour;
        if (version.isEmpty()) {
            status = Component.translatable("litelights.about.status.not_installed");
            colour = Theme.TEXT_DIM;
        } else if (mod.group() == Group.NOT_COMPATIBLE) {
            status = Component.translatable("litelights.about.status.incompatible");
            colour = Theme.ERROR;
        } else {
            status = Component.translatable("litelights.about.status.installed", version.get());
            colour = Theme.GOOD;
        }
        return Component.literal(mod.name()).withStyle(style -> style.withBold(true).withColor(Credits.rgb(Theme.TEXT_STRONG)))
                .append(Component.literal("  "))
                .append(status.copy().withStyle(style -> style.withColor(Credits.rgb(colour))));
    }

    /** The name of the site a link goes to, for its button. */
    static String site(String link) {
        if (link.startsWith("https://github.com/")) {
            return "GitHub";
        }
        return link.startsWith("https://www.curseforge.com/") ? "CurseForge" : "Modrinth";
    }

    /** The Modrinth (or CurseForge or GitHub) link for a mod that isn't installed, or null. */
    static String linkFor(Mod mod) {
        return mod.installedVersion().isEmpty() ? mod.link() : null;
    }
}
