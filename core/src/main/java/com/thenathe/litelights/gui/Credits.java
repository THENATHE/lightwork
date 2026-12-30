package com.thenathe.litelights.gui;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

/**
 * Every project Lightwork credits, for the Credits page: first those whose code is in the mod, then those
 * that gave it ideas, then the mods it works with. Each "used" text starts by saying which. Links go to Modrinth when the project is
 * there, otherwise CurseForge; Realistic Biomes is Marketplace content, so it links to
 * minecraft.net. The "used" text is the translation of {@code litelights.credits.<key>.used}.
 */
public final class Credits {
    public static final String PAGE = "credits";

    /** {@code site} names where the link goes, shown on its button. */
    public record Project(String key, String name, String author, String url, String site) {
        public String usedKey() {
            return "litelights.credits." + key + ".used";
        }
    }

    public static final List<Project> PROJECTS = List.of(
            new Project("vibrancy", "Vibrancy", "The Typhothanian", "https://modrinth.com/mod/vibrancy", "Modrinth"),
            new Project("fidelityfx", "FidelityFX SDK", "AMD", "https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK", "GitHub"),
            new Project("vectors", "Vectors", "xsoras", "https://modrinth.com/mod/vectors", "Modrinth"),
            new Project("hash_without_sine", "Hash without Sine", "Dave Hoskins", "https://www.shadertoy.com/view/4djSRW", "Shadertoy"),
            new Project("minimal_agx", "Minimal AgX Implementation", "Benjamin Wrensch",
                    "https://iolite-engine.com/blog_posts/minimal_agx_implementation", "iolite-engine.com"),
            new Project("catmull_rom_filter", "Catmull-Rom texture filter", "MJP",
                    "https://gist.github.com/TheRealMJP/c83b8c0f46b63f3a88a5986f4fa982b1", "GitHub"),
            new Project("sodium_density_culling", "Sodium Density Culling", "ol1v3",
                    "https://modrinth.com/mod/sodium-density-culling", "Modrinth"),
            new Project("immersivevfx", "ImmersiveVFX", "Shinyflvres",
                    "https://www.curseforge.com/minecraft/mc-mods/immersivevfx", "CurseForge"),
            new Project("realistic_biomes", "Realistic Biomes", "Oreville Studios",
                    "https://www.minecraft.net/en-us/article/lets-play-realistic-biomes", "minecraft.net"),
            new Project("big_water", "Big Water", "Tec", "https://modrinth.com/mod/big-water", "Modrinth"),
            new Project("particular", "Particular", "Chai", "https://modrinth.com/mod/particular", "Modrinth"),
            new Project("immersive_storms", "Immersive Storms", "TheDeathlyCow",
                    "https://modrinth.com/mod/immersive-storms", "Modrinth"),
            new Project("squall", "Squall", "comedy", "https://www.curseforge.com/minecraft/mc-mods/squall", "CurseForge"),
            new Project("tempestra", "Tempestra", "Moth_SKW", "https://modrinth.com/mod/tempestra", "Modrinth"),
            new Project("weather_glass", "Weather Glass", "duffopuffo",
                    "https://www.curseforge.com/minecraft/mc-mods/weather-glass", "CurseForge"),
            new Project("particle_rain", "Particle Rain", "pigcart", "https://modrinth.com/mod/particle-rain", "Modrinth"),
            new Project("wakes", "Wakes", "Goby56", "https://modrinth.com/mod/wakes", "Modrinth"),
            new Project("falling_leaves", "Falling Leaves", "Fourmisain", "https://modrinth.com/mod/fallingleaves", "Modrinth"),
            new Project("you_must_have_the_rain", "You Must Have The Rain", "AppleNButter",
                    "https://modrinth.com/mod/you-must-have-the-rain", "Modrinth"),
            new Project("snow", "Snow", "IMB11", "https://modrinth.com/mod/snow", "Modrinth"),
            new Project("skin_layers_3d", "3D Skin Layers", "tr7zw", "https://modrinth.com/mod/3dskinlayers", "Modrinth"),
            new Project("swinging_lanterns", "Swinging Lanterns", "Rilith", "https://modrinth.com/mod/swinging-lanterns", "Modrinth"),
            new Project("lava_particles_more", "Lava Particles | More", "stepqq",
                    "https://www.curseforge.com/minecraft/mc-mods/lava-particles-more", "CurseForge"),
            new Project("snow_real_magic", "Snow! Real Magic", "Snownee", "https://modrinth.com/mod/snow-real-magic", "Modrinth"),
            new Project("simple_clouds", "Simple Clouds", "nonamecrackers2",
                    "https://www.curseforge.com/minecraft/mc-mods/simple-clouds", "CurseForge"),
            new Project("protomanlys_weather", "ProtoManly's Weather", "ProtoManly",
                    "https://modrinth.com/mod/protomanlys-weather", "Modrinth"),
            new Project("superfancyclouds", "SuperFancyClouds: Refabricated", "Rivmun, after ami-wishes",
                "https://modrinth.com/mod/superfancyclouds-refabricated", "Modrinth"),
            new Project("create_sky", "Create: Sky", "LockBoss", "https://www.curseforge.com/minecraft/mc-mods/create-sky", "CurseForge"),
            new Project("dynamic_clouds", "Dynamic Clouds", "Möbius", "https://modrinth.com/mod/dynamic-clouds", "Modrinth"),
            new Project("voxy", "Voxy", "MCRcortex", "https://modrinth.com/mod/voxy", "Modrinth"),
            new Project("distant_horizons", "Distant Horizons", "the Distant Horizons team",
                    "https://modrinth.com/mod/distanthorizons", "Modrinth"),
            new Project("voxy_seedgen", "Voxy SeedGen", "Möbius", "https://www.curseforge.com/minecraft/mc-mods/voxy-seedgen", "CurseForge"),
            new Project("distant_horizons_seedgen", "Distant Horizons SeedGen", "Möbius",
                    "https://modrinth.com/mod/distant-horizons-seedgen", "Modrinth"),
            new Project("turbo_for_distant_horizons", "Turbo for Distant Horizons", "Pocky-l",
                    "https://modrinth.com/mod/turbo-for-distant-horizons", "Modrinth"),
            new Project("particle_core", "Particle Core", "fzzyhmstrs", "https://modrinth.com/mod/particle-core", "Modrinth"),
            new Project("asyncparticles", "AsyncParticles", "Harvey_Husky", "https://modrinth.com/mod/asyncparticles", "Modrinth"),
            new Project("entity_culling", "Entity Culling", "tr7zw", "https://modrinth.com/mod/entityculling", "Modrinth"),
            new Project("sodium_leaf_culling", "Sodium Leaf Culling", "ol1v3", "https://modrinth.com/mod/sodiumleafculling", "Modrinth"),
            new Project("blindspot", "Blindspot", "Cheter0410", "https://modrinth.com/mod/blindspot", "Modrinth"),
            new Project("afterburner", "Afterburner", "HamdanProfessional", "https://modrinth.com/mod/afterburner", "Modrinth"),
            new Project("crankshaft", "CrankShaft", "movblock", "https://modrinth.com/mod/crankshaft", "Modrinth"),
            new Project("flywheel", "Flywheel", "Jozufozu", "https://github.com/Engine-Room/Flywheel", "GitHub"),
            new Project("async_locator", "Async Locator", "bright_spark", "https://modrinth.com/mod/async-locator", "Modrinth"),
            new Project("bellows", "Bellows", "Smithed-MC", "https://modrinth.com/mod/smithed-bellows", "Modrinth"),
            new Project("continuity", "Continuity", "Pepper_Bell", "https://modrinth.com/mod/continuity", "Modrinth"),
            new Project("lambdynamiclights", "LambDynamicLights", "LambdAurora",
                    "https://modrinth.com/mod/lambdynamiclights", "Modrinth"),
            new Project("lambdabettergrass", "LambdaBetterGrass", "LambdAurora",
                    "https://modrinth.com/mod/lambdabettergrass", "Modrinth"),
            new Project("visuality", "Visuality", "PinkGoosik", "https://modrinth.com/mod/visuality", "Modrinth"),
            new Project("subtle_effects", "Subtle Effects", "MincraftEinstein",
                    "https://modrinth.com/mod/subtle-effects", "Modrinth"));

    private Credits() {
    }

    /** A project's name in bold, then "by" its author in the accent colour, as its card shows it. */
    static Component heading(Project project) {
        return Component.literal(project.name()).withStyle(style -> style.withBold(true).withColor(rgb(Theme.TEXT_STRONG)))
                .append(Component.literal("  "))
                .append(Component.translatable("litelights.credits.by", project.author())
                        .withStyle(style -> style.withColor(rgb(Theme.ACCENT))));
    }

    static TextColor rgb(int argb) {
        return TextColor.fromRgb(argb & 0xFFFFFF);
    }
}
