package com.thenathe.lightwork.config;

import com.thenathe.lightwork.render.hdr.HdrOutput;
import com.thenathe.lightwork.render.post.SmoothGradients;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Every built-in option, with the defaults from the plan (section 5). Each field is registered
 * with the shared config when this class loads.
 *
 * <p>Read values with {@code get()}, or {@code on()} / {@code value()} for primitives. Every
 * feature is ready from the start; owners report problems
 * and other mods taking over on {@code Feature.of(id)}. The feature ids are listed in
 * docs/SETTINGS-API.md.
 */
public final class LightworkOptions {
    private LightworkOptions() {
    }

    // Choices

    public enum AntiAliasing { OFF, FXAA, TAA }

    /**
     * How the world is brought from its render size up to the window's (render.feature.upscale): not
     * at all (the world is drawn at the window's size), a plain bilinear stretch, AMD's FSR 1 (EASU
     * and RCAS), or FSR 3's temporal upscaler, which also does the anti-aliasing.
     */
    public enum Upscaling { OFF, BILINEAR, FSR1, FSR3 }

    /** How large the sun and moon are drawn. Vanilla's size counts as five times that of the smallest. */
    public enum SunAndMoonSize {
        VANILLA(5), FOUR(4), THREE(3), TWO(2), ONE(1);

        private final int fifths;

        SunAndMoonSize(int fifths) {
            this.fifths = fifths;
        }

        /** Their width as a share of vanilla's. */
        public float scale() {
            return fifths / 5.0F;
        }
    }

    public enum SkyPalette { VANILLA_COLOURS, COMPUTED }

    /**
     * Layered (render.feature.clouds.LayeredClouds): Fancy's boxes in several levels, with tall clouds reaching
     * through them, following the weather. The Dynamic clouds went with 26.4 (1.3.0); a saved Dynamic is read as
     * Layered (ConfigMigrations, schema 6).
     */
    public enum Clouds { OFF, FLAT, FANCY, LAYERED }

    public enum FogLook { VANILLA, HAZE, OFF }

    public enum GradeSchedule { OFF, ALL_DAY, BY_TIME_OF_DAY }

    /**
     * How the sun, the moon and lamps light the world: the game's own light, that with shadows from grid
     * rays, or that with the graphics card's ray tracing as well. {@link LightingPlan} says what each comes to.
     *
     * <p>Players see three modes, Vanilla, Grid and Ray Traced. Grid with
     * {@link #GRID_SUNLIGHT} on is drawn as {@code REALTIME}, which was a mode of its own: the same
     * shadows with the sun's and the moon's own light added. That name is still a value for the code that
     * asks what is drawn and for what sets it directly, but it isn't in the list, and a file that has it is
     * read as Grid with the row on ({@link ConfigMigrations#gridRays}).
     */
    public enum LightingMode { VANILLA, GRID, REALTIME, RAY_TRACED }

    /** Which lights mobs cast shadows from: none, the sun and moon, lamps, or all of them. */
    public enum MobShadows { OFF, SUN_AND_MOON, TORCHES, ALL }

    /** For speed-ups another mod may do as well: Automatic leaves it to that mod when it is there. */
    public enum Automatic { AUTOMATIC, ON, OFF }

    /** Relit: the sun also relights the world. Shadows only: vanilla's light with shadows added. */
    public enum LightModel { RELIT, SHADOWS_ONLY }

    /** How the edges of shadows get soft: not at all, or by a blur over the picture of what the rays found. */
    public enum ShadowEdges { OFF, BLUR }

    /** How much of the screen sends new shadow rays in a frame, where these are sent once the world is drawn. */
    public enum ShadowRefresh { EVERY_FRAME, HALF, QUARTER }

    /** The size of an effect's own picture along each side of the screen: Half is a quarter of the pixels, Quarter a sixteenth. */
    public enum EffectResolution {
        FULL, HALF, QUARTER;

        /** How many times the picture is halved along each side. */
        public int halvings() {
            return ordinal();
        }

        /** How many pixels of the screen lie side by side in one of the picture. */
        public int divisor() {
            return 1 << halvings();
        }

        /** The width or height of the picture for one of the screen. */
        public int of(int screenPixels) {
            return Math.max(1, screenPixels / divisor());
        }

        /**
         * The same where the world is drawn smaller than the window and the picture goes by the window's size. Never more
         * than the world is drawn in, as the depth has nothing in between, so Full is as large as ever. A pixel short of
         * that is only the rounding.
         */
        public int of(int screenPixels, int windowPixels) {
            int size = Math.max(of(screenPixels), of(windowPixels));
            return size >= screenPixels - 1 ? screenPixels : size;
        }
    }

    /**
     * How many lamps send a shadow ray at a pixel, the strongest there. A pixel has an answer for 64 lamps at most
     * (the lighting module's LampSlots), so 64 is every lamp. There was a step All, which never differed from it: a file that
     * says so is read as 64 ({@link ConfigMigrations#gridRays}).
     */
    public enum TorchShadowCulling {
        LAMPS_8(8), LAMPS_16(16), LAMPS_32(32), LAMPS_64(64);

        private final int lamps;

        TorchShadowCulling(int lamps) {
            this.lamps = lamps;
        }

        public int lamps() {
            return lamps;
        }
    }

    public enum TorchLightResolution { FULL, HALF }

    /** How often sunbeams are worked out at most. The frames in between show the last ones, moved with the camera. */
    public enum SunbeamRate {
        EVERY_FRAME(Integer.MAX_VALUE), RATE_120(120), RATE_60(60), RATE_30(30);

        private final int perSecond;

        SunbeamRate(int perSecond) {
            this.perSecond = perSecond;
        }

        public int perSecond() {
            return perSecond;
        }
    }

    /**
     * How large the cubes are whose torches send one shadow ray for all of them, to ground that is further away than
     * the cube is wide. The cubes are a fixed grid in the world.
     */
    public enum SharedTorchShadows {
        OFF(1), BLOCKS_2(2), BLOCKS_3(3), BLOCKS_4(4), BLOCKS_5(5);

        private final int blocks;

        SharedTorchShadows(int blocks) {
            this.blocks = blocks;
        }

        public int blocks() {
            return blocks;
        }
    }

    public enum FarShadows { OFF, SCREEN_SPACE, ADVANCED }

    /** How finely sunbeams are drawn: quarter, half or full resolution, full with three times the slices, or with rays through the world. */
    public enum SunbeamQuality { LOW, MEDIUM, HIGH, ULTRA, RAY_TRACED }

    /** Natural is shown as Natural; Enhanced keeps the water texture's pixel look with Natural's shading. */
    public enum WaterPalette { VANILLA_COLOURS, ENHANCED, NATURAL }

    public enum JumpSplash { OFF, BASIC, ADVANCED }

    /** Whether foam on flowing water stays where it forms (Stationary) or travels downstream with the current (Drifting). */
    public enum FoamMotion { STATIONARY, DRIFTING }

    /** The water the ocean waves run up the beach: clear water, foam up and back, or foam up and clear water back. */
    public enum ShoreFilm { WATER, FOAM, FOAM_IN_WATER_OUT }

    /** How water's sparkles move: Still only with the viewpoint, Gentle and Lively also with the waves. */
    public enum WaterSparkle { STILL, GENTLE, LIVELY }

    /** How ore and crystal sparkles move: Still only with the viewpoint, Gentle by themselves on the clock. */
    public enum OreSparkle { STILL, GENTLE }

    /**
     * How water, ice and what else mirrors finds what it shows. Current looks for it on the screen in a few steps and
     * has a plain sky behind it; the others are described in docs/ARCHITECTURE.md, "Reflections".
     */
    public enum ReflectionKind { CURRENT, SCREEN_SPACE, RAY_TRACED }

    public enum MirrorDetail { COARSE, BALANCED, FINE }

    public enum ParticleDensity { FULL, SPARSE, OFF }


    /** How many dust specks float in the air: none, a tenth, a quarter, a half, as many as before 1.2.4, or twice that. */
    public enum DustAmount { OFF, SPOTLESS, CLEAN, TIDY, DUSTY, FILTHY }

    /** Shown as Vanilla, Vanilla+ (vanilla's rain and snow with a Lightwork layer) and Enhanced (Lightwork's own). */
    public enum PrecipitationLook { VANILLA, VANILLA_PLUS, LIGHTWORK }

    public enum WeatherDensity { LIGHT, MEDIUM, HEAVY, DENSE }

    /** Where the mist banks' wisps are worked out: for every pixel, or at the terrain's vertices and blended across each face. */
    public enum MistWisps { PER_PIXEL, PER_VERTEX }

    /** Snowy leaves near and far: none, only the top of the leaf block, or the whole block white. */
    public enum SnowyLeavesLook { OFF, TOPS, WHOLE }

    /** The six storm types, each with its own fog and mist (or sandstorm dust) rows. Haboob is a sandstorm with thunder. */
    public enum StormType { RAIN, THUNDERSTORM, SNOW, BLIZZARD, SANDSTORM, HABOOB }

    /** How thick a storm's fog gets. Normal is the fog as it was before these rows existed. */
    public enum StormFog { LIGHT, NORMAL, DENSE, VERY_DENSE }

    /** Whether a storm brings its mist or dust to the Mist field, as thick as the Weather density says. */
    public enum StormClouds { OFF, FOLLOW_DENSITY }

    /** The pixel grid weather on glass is drawn on: 16 (vanilla's) or 32 to a block. */

    /** How far around you particles reach: Near is the classic distance. */
    public enum SpawnDistance { NEAR, MEDIUM, FAR, VERY_FAR }

    /** Beyond Near: the same count spread wider, or Near's density over the whole area. */
    public enum DistanceFill { SPREAD, FILL }

    /** The glow colour of enchantment outlines; one fixed colour, not one per item. */
    public enum GlowColour { ENCHANT, BLUE, CYAN, GREEN, GOLD, RED, WHITE }

    /** The sets of grade sliders: one for the whole day, or one per time of day. */
    public enum GradeTime { ALL_DAY, DAWN, MIDDAY, DUSK, NIGHT }

    /** The cloud choice with a reach and shadows of its own: Layered. */
    private static boolean reachesFar(Clouds clouds) {
        return clouds == Clouds.LAYERED;
    }

    // General

    public static final EnumOption<AntiAliasing> ANTI_ALIASING = EnumOption.builder("general.anti_aliasing", AntiAliasing.class, AntiAliasing.OFF)
            .at(Pages.GENERAL, "image").feature("fxaa")
            .enabledWhen(values -> values.get(LightworkOptions.UPSCALING) != Upscaling.FSR3)
            .choiceCost(AntiAliasing.FXAA, Cost.LOW).choiceCost(AntiAliasing.TAA, Cost.MEDIUM)
            .choiceFeature(AntiAliasing.TAA, "taa")
            .register();

    /** The picture in half floats without HDR; the tonemap pass brings light above white under it (render.hdr.HdrOutput). */
    public static final BoolOption SOFT_HIGHLIGHTS = BoolOption.builder("general.soft_highlights", false)
            .at(Pages.GENERAL, "image").cost(Cost.LOW).detail(HdrOutput::softHighlightsStatus).register();

    /** A fine grain wherever something is rounded to the picture's 8 bits (render.post.SmoothGradients). */
    public static final BoolOption SMOOTH_GRADIENTS = BoolOption.builder("general.smooth_gradients", true)
            .at(Pages.GENERAL, "image").detail(SmoothGradients::status).register();

    // Upscaling: the world drawn smaller than the window and brought up to its size (docs/FSR-DESIGN.md).
    public static final EnumOption<Upscaling> UPSCALING = EnumOption.builder("general.upscaling", Upscaling.class, Upscaling.OFF)
            .at(Pages.GENERAL, "upscaling").feature("upscaling")
            .choiceTag(Upscaling.BILINEAR, "lightwork.tag.experimental")
            .choiceTag(Upscaling.FSR1, "lightwork.tag.experimental")
            .choiceTag(Upscaling.FSR3, "lightwork.tag.experimental")
            .register();
    /** Percent of the window's size per side; AMD's named points are labelled (render.feature.upscale.RenderScale). */
    public static final IntOption RENDER_SCALE = IntOption.builder("general.render_scale", 67, 50, 100, 1)
            .at(Pages.GENERAL, "upscaling").feature("upscaling").format(ValueFormat.RENDER_SCALE)
            .lockedTag("lightwork.tag.upscaling_off")
            .enabledWhen(values -> values.get(LightworkOptions.UPSCALING) != Upscaling.OFF).register();
    /** RCAS's sharpening after the upscale; 0 skips the pass (render.feature.upscale.FsrConstants). */
    public static final FloatOption UPSCALE_SHARPNESS = FloatOption.builder("general.upscale_sharpness", 0.5F, 0.0F, 1.0F, 0.05F)
            .at(Pages.GENERAL, "upscaling").feature("upscaling")
            .lockedTag("lightwork.tag.fsr_only")
            .enabledWhen(values -> values.get(LightworkOptions.UPSCALING) == Upscaling.FSR1
                || values.get(LightworkOptions.UPSCALING) == Upscaling.FSR3).register();

    // HDR output (render.hdr.HdrOutput). Only the first row asks for it; the rest say how bright things are.
    public static final BoolOption HDR = BoolOption.builder("general.hdr", false)
            .at(Pages.GENERAL, "hdr").cost(Cost.LOW).tag("lightwork.tag.experimental").detail(HdrOutput::status).register();
    /** Nits; the lowest step follows the screen. */
    public static final IntOption HDR_WHITE = IntOption.startingAt(new NamedStep("automatic", "lightwork.option.general.hdr_white.automatic"),
                "general.hdr_white", 80, 500, 5)
            .at(Pages.GENERAL, "hdr").format(ValueFormat.NITS)
            .lockedTag("lightwork.tag.hdr_off").enabledWhen(values -> values.get(LightworkOptions.HDR)).register();
    public static final IntOption HDR_PEAK = IntOption.startingAt(new NamedStep("automatic", "lightwork.option.general.hdr_peak.automatic"),
                "general.hdr_peak", 250, 4000, 50)
            .at(Pages.GENERAL, "hdr").format(ValueFormat.NITS)
            .lockedTag("lightwork.tag.hdr_off").enabledWhen(values -> values.get(LightworkOptions.HDR)).register();
    /** How far light sources go from white towards the peak. */
    public static final FloatOption HDR_GLOW = FloatOption.builder("general.hdr_glow", 0.6F, 0.0F, 1.0F, 0.05F)
            .at(Pages.GENERAL, "hdr").format(ValueFormat.PERCENT)
            .lockedTag("lightwork.tag.hdr_off").enabledWhen(values -> values.get(LightworkOptions.HDR)).register();

    /**
     * Softer greens and fog that suits the biomes of other mods. It has the id of the row for the greens, which are seen
     * nearly everywhere: where a file has the two apart (general.modded_biome_fog), they decide.
     */
    public static final BoolOption WORLD_COLOURS = BoolOption.builder("general.natural_foliage", true)
            .at(Pages.GENERAL, "image").register();

    public static final BoolOption GATHERED_SUNBEAMS = BoolOption.builder("general.speed_ups.gathered_sunbeams", true)
            .at(Pages.GENERAL, "speed_ups").register();

    /** Land that shows next to nothing of its texture is shaded for two by two pixels at once ({@code render.pipeline.LandShading}). */
    public static final BoolOption COARSE_LAND = BoolOption.builder("general.speed_ups.coarse_land", true)
            .at(Pages.GENERAL, "speed_ups").feature("coarse_land").needsMod(RequiredMod.SODIUM).register();

    // The Mac troubleshooting rows (general.mac.*), hidden and read by nothing since 1.0.4, went in
    // 1.3.7; a value an old file saved for them is left unread there (DECISIONS, generalpass-137).

    // Sky

    public static final EnumOption<SkyPalette> SKY_PALETTE = EnumOption.builder("sky.palette", SkyPalette.class, SkyPalette.COMPUTED)
            .at(Pages.SKY, "sky").cost(Cost.LOW).feature("sky").register();
    public static final EnumOption<SunAndMoonSize> SUN_AND_MOON_SIZE =
            EnumOption.builder("sky.sun_and_moon_size", SunAndMoonSize.class, SunAndMoonSize.VANILLA)
            .at(Pages.SKY, "sky").register();
    public static final BoolOption FALLING_STARS = BoolOption.builder("sky.falling_stars", true)
            .at(Pages.SKY, "sky").register();
    // Layered by default since 1.3.1, the owner's choice (defaults131); Fancy before.
    public static final EnumOption<Clouds> CLOUDS = EnumOption.builder("sky.clouds", Clouds.class, Clouds.LAYERED)
            .at(Pages.SKY, "clouds").feature("clouds").choiceCost(Clouds.OFF, Cost.FREE).choiceCost(Clouds.FLAT, Cost.LOW)
            .choiceFeature(Clouds.LAYERED, "layered_clouds").choiceTag(Clouds.LAYERED, "lightwork.tag.experimental")
            .cost(Cost.MEDIUM).register();
    /** Flat and Fancy only: the Layered clouds have levels of their own. */
    public static final IntOption CLOUD_LAYERS = IntOption.builder("sky.cloud_layers", 2, 1, 2, 1)
            .at(Pages.SKY, "clouds").feature("clouds").cost(Cost.LOW).lockedTag("lightwork.tag.flat_fancy_clouds_only")
            .enabledWhen(values -> values.get(LightworkOptions.CLOUDS) == Clouds.FLAT || values.get(LightworkOptions.CLOUDS) == Clouds.FANCY)
            .register();
    /** How far the Layered clouds reach, in blocks. Steps of 64 as before, so every saved reach is still a step. */
    public static final IntOption CLOUD_REACH = IntOption.builder("sky.cloud_reach", 8192, 384, 16384, 64)
            .at(Pages.SKY, "clouds").format(ValueFormat.BLOCKS).feature("layered_clouds").cost(Cost.LOW)
            .lockedTag("lightwork.tag.layered_clouds_only")
            .enabledWhen(values -> reachesFar(values.get(LightworkOptions.CLOUDS))).register();
    /**
     * The Layered clouds' shadows on the land, near and far. Only the shadows they cast: their shading of themselves
     * doesn't depend on it.
     */
    public static final BoolOption CLOUD_SHADOWS = BoolOption.builder("sky.cloud_shadows", true)
            .at(Pages.SKY, "clouds").feature("layered_clouds").cost(Cost.LOW).credit()
            .lockedTag("lightwork.tag.layered_clouds_only")
            .enabledWhen(values -> reachesFar(values.get(LightworkOptions.CLOUDS))).register();
    /**
     * How many of the Layered clouds' levels are drawn, from the low one up
     * (Layered Clouds' LayeredLevels); tall clouds reach up through as many.
     */
    public static final IntOption CLOUD_LEVELS = IntOption.builder("sky.cloud_levels", 4, 1, 4, 1)
            .at(Pages.SKY, "clouds").feature("layered_clouds").cost(Cost.LOW)
            .lockedTag("lightwork.tag.layered_clouds_only")
            .enabledWhen(values -> values.get(LightworkOptions.CLOUDS) == Clouds.LAYERED).register();
    /**
     * How far out the Layered clouds keep their finest boxes before far chunks draw wider ones (Layered Clouds 1.4.0's
     * detail, LayeredChunks.select). 100% is the distance every earlier version used, so a settings file without it
     * draws as before.
     */
    public static final FloatOption CLOUD_DETAIL = layeredCloudsRow(
            FloatOption.builder("sky.cloud_detail", 1.0F, 0.5F, 3.0F, 0.25F).cost(Cost.LOW));
    /**
     * The Layered clouds' fair-weather settings (Layered Clouds' FairClouds, layered-density-123): how much of the sky
     * the ordinary clouds cover, shared between the levels, how large the largest grow, how much
     * sizes vary, how much of the low level is tall clouds and (fair-125) how often the sky opens into clear patches.
     * Storms keep their own clouds. A settings file without them loads the defaults, which are
     * FairClouds.ONE_THREE_DEFAULTS' values; the rows are read with Layered Clouds 1.9.0's meaning (the same sizes
     * and amounts, drawn as heaps of puffs in many forms), so a file saved at 1.2.2's defaults gets 1.3.0's larger largest clouds
     * without being rewritten, and 1.2.1's sizes still give 1.2.1's sky.
     */
    public static final FloatOption CLOUD_DENSITY = layeredCloudsRow(FloatOption.builder("sky.cloud_density", 1.0F, 0.1F, 2.0F, 0.05F));
    public static final FloatOption CLOUD_LARGEST = layeredCloudsRow(FloatOption.builder("sky.cloud_largest", 2.0F, 0.5F, 3.0F, 0.1F));
    public static final FloatOption CLOUD_SIZE_VARIATION = layeredCloudsRow(
            FloatOption.builder("sky.cloud_size_variation", 0.6F, 0.0F, 1.0F, 0.05F));
    public static final FloatOption CLOUD_TALL = layeredCloudsRow(FloatOption.builder("sky.cloud_tall", 0.5F, 0.0F, 0.8F, 0.05F));
    public static final FloatOption CLOUD_CLEAR_PATCHES = layeredCloudsRow(
            FloatOption.builder("sky.cloud_clear_patches", 0.3F, 0.0F, 1.0F, 0.05F));
    /**
     * How much the climate of the land counts for the Layered clouds over it: fewer over land without rain, more over
     * jungles and swamps (render.feature.clouds.ClimateCover). Lightwork's own: a mod that shares the clouds' settings
     * doesn't see it.
     */
    public static final FloatOption CLOUD_CLIMATE = layeredCloudsRow(
            FloatOption.builder("sky.cloud_climate", 0.5F, 0.0F, 1.0F, 0.05F).credit());
    /** How many of the Layered clouds are gone at night, so more of the stars, the aurora and the meteors shows. */
    public static final FloatOption CLOUD_CLEAR_NIGHTS = layeredCloudsRow(
            FloatOption.builder("sky.cloud_clear_nights", 0.3F, 0.0F, 1.0F, 0.05F).credit());
    /**
     * How high the clouds float, as vanilla's 192 moved up or down: the dimension's own height shifts
     * by the difference. Hidden while Sodium Extra is installed, whose cloud height the Sky page's row
     * then sets instead (gui.CloudRows).
     */
    public static final IntOption CLOUD_HEIGHT = IntOption.builder("sky.cloud_height", 192, 64, 512, 4)
            .at(Pages.SKY, "clouds").format(ValueFormat.BLOCKS).lockedTag("lightwork.tag.clouds_off")
            .enabledWhen(values -> values.get(LightworkOptions.CLOUDS) != Clouds.OFF)
            .shownWhen(() -> !com.thenathe.lightwork.gui.CloudRows.sodiumExtraOwnsHeight()).register();
    /** How solid the clouds are, against how each kind has always been drawn. */
    public static final FloatOption CLOUD_OPACITY = FloatOption.builder("sky.cloud_opacity", 1.0F, 0.5F, 1.2F, 0.05F)
            .at(Pages.SKY, "clouds").lockedTag("lightwork.tag.clouds_off")
            .enabledWhen(values -> values.get(LightworkOptions.CLOUDS) != Clouds.OFF).register();

    // Fog

    public static final EnumOption<FogLook> FOG_LOOK = EnumOption.builder("fog.look", FogLook.class, FogLook.HAZE)
            .at(Pages.FOG, "fog").feature("atmospheric_fog").cost(Cost.LOW)
            .choiceCost(FogLook.VANILLA, Cost.FREE).choiceCost(FogLook.OFF, Cost.FREE).register();
    public static final FloatOption FOG_DENSITY = FloatOption.builder("fog.density", 1.0F, 0.0F, 2.0F, 0.05F)
            .at(Pages.FOG, "fog").feature("atmospheric_fog")
            .enabledWhen(values -> values.get(LightworkOptions.FOG_LOOK) == FogLook.HAZE).register();
    public static final BoolOption MIST_BANKS = BoolOption.builder("fog.mist_banks", true)
            .at(Pages.FOG, "mist").cost(Cost.MEDIUM).register();
    /**
     * Mist wisp detail (mist-wisps-121, the owner's choice to compare): the mist banks' drifting wisps
     * per pixel, as always, or per vertex on the terrain (include/skyfog/atmosphere.glsl). A uniform
     * bit, so it changes at once; a settings file without it loads Per pixel.
     */
    public static final EnumOption<MistWisps> MIST_WISPS = EnumOption.builder("fog.mist_wisps", MistWisps.class, MistWisps.PER_PIXEL)
            .at(Pages.FOG, "mist").feature("atmospheric_fog").cost(Cost.MEDIUM).choiceCost(MistWisps.PER_VERTEX, Cost.LOW)
            .lockedTag("lightwork.tag.mist_banks_only")
            .enabledWhen(values -> values.get(LightworkOptions.FOG_LOOK) == FogLook.HAZE && values.get(LightworkOptions.MIST_BANKS))
            .register();
    /**
     * How far the rolling mist (the Mist field) reaches and how many layers of it lie on one another,
     * new in 1.0.7 on the Weather page's Rain and snow. They serve every source of rolling mist, not
     * only rain's, so since 1.3.7 they sit here with the Mist banks (the owner's choice after the
     * general pass); the saved keys keep their weather. prefix.
     */
    public static final IntOption MIST_DISTANCE = IntOption.builder("weather.mist_distance", 112, 32, 256, 16)
            .at(Pages.FOG, "mist").format(ValueFormat.BLOCKS).cost(Cost.LOW)
            .enabledWhen(LightworkOptions::anyMist).register();
    public static final IntOption MIST_LAYERS = IntOption.builder("weather.mist_layers", 1, 1, 4, 1)
            .at(Pages.FOG, "mist").cost(Cost.LOW)
            .enabledWhen(LightworkOptions::anyMist).register();
    /** Of the picture the rolling mist is worked out in. Half is what it always had. */
    public static final EnumOption<EffectResolution> MIST_RESOLUTION = EnumOption.builder("fog.mist_resolution",
                    EffectResolution.class, EffectResolution.HALF)
            .at(Pages.FOG, "mist").cost(Cost.LOW).choiceCost(EffectResolution.FULL, Cost.MEDIUM)
            .enabledWhen(LightworkOptions::anyMist).register();

    // Lighting

    public static final BoolOption HALO = BoolOption.builder("lighting.halo", true)
            .at(Pages.LIGHTING, "bloom").cost(Cost.MEDIUM).feature("bloom").register();
    public static final FloatOption HALO_STRENGTH = FloatOption.builder("lighting.halo_strength", 1.0F, 0.0F, 2.0F, 0.05F)
            .at(Pages.LIGHTING, "bloom").feature("bloom").needs(HALO).register();
    public static final BoolOption GLOW_HEAT = BoolOption.builder("lighting.glow_heat", true)
            .at(Pages.LIGHTING, "light").cost(Cost.LOW).register();
    public static final BoolOption NIGHT_TONE = BoolOption.builder("lighting.night_tone", true)
            .at(Pages.LIGHTING, "light").register();
    public static final BoolOption HEAT_SHIMMER = BoolOption.builder("lighting.heat_shimmer", true)
            .at(Pages.LIGHTING, "light").cost(Cost.LOW).feature("heat_shimmer").register();
    public static final BoolOption SUNBEAMS = BoolOption.builder("lighting.sunbeams", true)
            .at(Pages.LIGHTING, "light_rays").cost(Cost.MEDIUM).feature("light_rays").enabledWhen(LightingPlan::anySun).register();
    public static final BoolOption UNDERWATER_SUNBEAMS = BoolOption.builder("lighting.underwater_sunbeams", true)
            .at(Pages.LIGHTING, "light_rays").cost(Cost.MEDIUM).feature("underwater_rays").register();
    /** Of the sunbeams in the air and, at {@link #UNDERWATER_SUNBEAM_SHARE} of it, of those under water. */
    public static final FloatOption SUNBEAM_STRENGTH = FloatOption.builder("lighting.sunbeam_strength", 2.0F, 0.0F, 4.0F, 0.1F)
            .at(Pages.LIGHTING, "light_rays").feature("light_rays").enabledWhen(LightworkOptions::anySunbeams).register();
    /** Under water the strength had a row of its own until 2.2.0, at 1.5 where the other was at 2. */
    public static final float UNDERWATER_SUNBEAM_SHARE = 0.75F;
    public static final EnumOption<SunbeamQuality> SUNBEAM_QUALITY = EnumOption.builder("lighting.sunbeam_quality",
                    SunbeamQuality.class, SunbeamQuality.LOW)
            .at(Pages.LIGHTING, "light_rays").feature("light_rays").cost(Cost.LOW)
            .choiceCost(SunbeamQuality.HIGH, Cost.MEDIUM).choiceCost(SunbeamQuality.ULTRA, Cost.HIGH)
            .choiceCost(SunbeamQuality.RAY_TRACED, Cost.HIGH).choiceNeedsMod(SunbeamQuality.RAY_TRACED, RequiredMod.SODIUM)
            .choiceFeature(SunbeamQuality.RAY_TRACED, LightOptions.TRACED_SUNBEAMS_FEATURE).detail(LightDetails::sunbeamQuality)
            .enabledWhen(values -> anySunbeams(values) || lampShaftsPossible(values))
            .forcedWhen(LightingPlan::tracesEverything, SunbeamQuality.RAY_TRACED, "lightwork.tag.all_ray_traced").register();
    /** Sunbeams cost the same in every frame, so without this they take most from whoever has the most frames. */
    public static final EnumOption<SunbeamRate> SUNBEAM_RATE = EnumOption.builder("lighting.sunbeam_rate", SunbeamRate.class, SunbeamRate.RATE_60)
            .at(Pages.LIGHTING, "light_rays").feature("light_rays").cost(Cost.LOW).choiceCost(SunbeamRate.EVERY_FRAME, Cost.MEDIUM)
            .enabledWhen(values -> anySunbeams(values) || lampShaftsPossible(values)).register();
    /** Light in the air around ray traced lamps, a part of the Ray traced quality with a switch of its own. */
    public static final BoolOption LAMP_SHAFTS = BoolOption.builder("lighting.lamp_shafts", true)
            .at(Pages.LIGHTING, "light_rays").feature(LightOptions.TRACED_SUNBEAMS_FEATURE).cost(Cost.MEDIUM).needsMod(RequiredMod.SODIUM)
            .enabledWhen(values -> SUNBEAM_QUALITY.effective(values) == SunbeamQuality.RAY_TRACED && lampShaftsPossible(values)).register();
    /**
     * Over how many frames the Ray traced quality spreads the points it sends rays from; 1 asks all of them in
     * every frame. Ultra's halving has its own switch, {@link #GATHERED_SUNBEAMS}.
     */
    public static final IntOption SUNBEAM_FRAMES = IntOption.builder("lighting.sunbeam_frames", 2, 1, 10, 1)
            .at(Pages.LIGHTING, "light_rays").feature(LightOptions.TRACED_SUNBEAMS_FEATURE).needsMod(RequiredMod.SODIUM)
            .format(ValueFormat.FRAMES).needs(SUNBEAMS)
            .enabledWhen(values -> SUNBEAM_QUALITY.effective(values) == SunbeamQuality.RAY_TRACED && values.get(LightworkOptions.LIGHTING_MODE) == LightingMode.RAY_TRACED)
            .register();
    /**
     * Of the picture the Ray traced quality and the lamp shafts are worked out in. Half is what they always had; the other
     * qualities have their resolution from {@link #SUNBEAM_QUALITY}.
     */
    public static final EnumOption<EffectResolution> TRACED_SUNBEAM_RESOLUTION = EnumOption.builder("lighting.traced_sunbeam_resolution",
                    EffectResolution.class, EffectResolution.HALF)
            .at(Pages.LIGHTING, "light_rays").feature(LightOptions.TRACED_SUNBEAMS_FEATURE).needsMod(RequiredMod.SODIUM)
            .cost(Cost.MEDIUM).choiceCost(EffectResolution.FULL, Cost.HIGH)
            .enabledWhen(values -> SUNBEAM_QUALITY.effective(values) == SunbeamQuality.RAY_TRACED && values.get(LightworkOptions.LIGHTING_MODE) == LightingMode.RAY_TRACED)
            .register();
    /** The warm glow of a sunlit spot with shade around it, and the light moving over the floor under water. */
    public static final BoolOption SUNBEAM_LANDING = BoolOption.builder("lighting.sunbeam_landing", true)
            .at(Pages.LIGHTING, "light_rays").feature("light_rays")
            .enabledWhen(LightworkOptions::anySunbeams).register();
    /** A plain filter in place of the depth-aware one that blends sunbeams in (sunbeams-high-121); off keeps the look. */
    public static final BoolOption SUNBEAM_QUICK_EDGES = BoolOption.builder("lighting.sunbeam_quick_edges", false)
            .at(Pages.LIGHTING, "light_rays").feature("light_rays")
            .enabledWhen(LightworkOptions::anySunbeams).register();
    public static final BoolOption GLINT_WATER = BoolOption.builder("lighting.glint_water", true)
            .at(Pages.LIGHTING, "glint").cost(Cost.LOW).feature("glint").register();
    public static final EnumOption<WaterSparkle> WATER_SPARKLE = EnumOption.builder("lighting.water_sparkle",
                    WaterSparkle.class, WaterSparkle.GENTLE)
            .at(Pages.LIGHTING, "glint").feature("glint").needs(GLINT_WATER).register();
    // The glint sliders (0.9.7, followb097) replace Glint softness: 50% is each one's default, and
    // GlintScale says what the rest of the range means. Glint under water follows the water's.
    public static final FloatOption GLINT_WATER_SOFTNESS = glintSlider("lighting.glint_water_softness", LightworkOptions::waterGlint);
    public static final FloatOption GLINT_WATER_INTENSITY = glintSlider("lighting.glint_water_intensity", LightworkOptions::waterGlint);
    public static final BoolOption GLINT_ICE_SNOW = BoolOption.builder("lighting.glint_ice_snow", true)
            .at(Pages.LIGHTING, "glint").cost(Cost.LOW).feature("glint").register();
    public static final BoolOption GLINT_METAL_GLASS = BoolOption.builder("lighting.glint_metal_glass", true)
            .at(Pages.LIGHTING, "glint").cost(Cost.LOW).feature("glint").register();
    public static final BoolOption GLINT_SAND_STONE = BoolOption.builder("lighting.glint_sand_stone", false)
            .at(Pages.LIGHTING, "glint").cost(Cost.LOW).feature("glint").register();
    // Ores and crystals had their glimmer under sand and stone until 0.9.9 (shimmer099).
    public static final BoolOption GLINT_ORES = BoolOption.builder("lighting.glint_ores", true)
            .at(Pages.LIGHTING, "glint").cost(Cost.LOW).feature("glint").register();
    // Still is 0.9.9's look, slowed down; Gentle (oreglint) doesn't change as you move.
    public static final EnumOption<OreSparkle> ORE_SPARKLE = EnumOption.builder("lighting.ore_sparkle",
                    OreSparkle.class, OreSparkle.GENTLE)
            .at(Pages.LIGHTING, "glint").feature("glint").needs(GLINT_ORES).register();
    public static final FloatOption GLINT_GROUND_SOFTNESS = glintSlider("lighting.glint_ground_softness", LightworkOptions::groundGlint);
    public static final FloatOption GLINT_GROUND_INTENSITY = glintSlider("lighting.glint_ground_intensity", LightworkOptions::groundGlint);
    public static final BoolOption SUBMERGED_GLINT = BoolOption.builder("lighting.submerged_glint", true)
            .at(Pages.LIGHTING, "glint").cost(Cost.LOW).feature("glint").register();

    // Colour grading

    public static final EnumOption<GradeSchedule> GRADE_SCHEDULE = EnumOption.builder("colour_grade.schedule", GradeSchedule.class, GradeSchedule.BY_TIME_OF_DAY)
            .at(Pages.COLOUR_GRADING, "grading").feature("colour_grading").register();

    /** Which time of day the sliders edit. Screen state, not saved; the screen changes it. */
    private static volatile GradeTime editedGradeTime = GradeTime.DAWN;

    private static final Map<GradeTime, ColourGrade> GRADES = registerGrades();

    // Shadows

    public static final EnumOption<LightingMode> LIGHTING_MODE = EnumOption.builder("lighting.mode", LightingMode.class, LightingMode.GRID)
            .at(Pages.SHADOWS, "shadows").feature("shadows").cost(Cost.HIGH).choiceCost(LightingMode.VANILLA, Cost.FREE)
            .choiceNeedsMod(LightingMode.REALTIME, RequiredMod.SODIUM).choiceNeedsMod(LightingMode.RAY_TRACED, RequiredMod.SODIUM)
            .choiceFeature(LightingMode.RAY_TRACED, LightOptions.RAY_TRACING_FEATURE)
            .choiceUnlisted(LightingMode.REALTIME)
            // What Realtime was at the end was tried under this name next to an older Realtime.
            .formerChoice("realtime_plus", LightingMode.REALTIME)
            // and what Grid was up to 2.2.3
            .formerChoice("lite", LightingMode.GRID).register();
    /**
     * Grid with the sun's and the moon's own light, which is what Realtime was. Off for new players, as Grid
     * was their mode and the row changes how lit ground looks; the shadows are the same either way.
     */
    public static final BoolOption GRID_SUNLIGHT = BoolOption.builder("lighting.grid_sunlight", false)
            .at(Pages.SHADOWS, "shadows").feature("shadows").cost(Cost.MEDIUM).needsMod(RequiredMod.SODIUM)
            .enabledWhen(values -> values.get(LightworkOptions.LIGHTING_MODE) == LightingMode.GRID).register();
    public static final EnumOption<LightModel> LIGHT_MODEL = EnumOption.builder("shadows.light_model", LightModel.class, LightModel.RELIT)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightingPlan::anySun).choiceCost(LightModel.RELIT, Cost.MEDIUM)
            .cost(Cost.LOW).register();
    public static final FloatOption SHADOW_DARKNESS = FloatOption.builder("shadows.darkness", 1.0F, 0.0F, 1.0F, 0.05F)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightOptions::anyShadow).register();
    public static final FloatOption SUN_BRIGHTNESS = FloatOption.builder("shadows.sun_brightness", 0.0F, 0.0F, 1.0F, 0.05F)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightOptions::anyShadow).register();
    public static final FloatOption SUNLIGHT_COLOUR = FloatOption.builder("shadows.sunlight_colour", 1.0F, 0.0F, 2.0F, 0.05F)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightingPlan::anySun).register();
    public static final IntOption SHADOW_REACH = IntOption.builder("shadows.reach", 192, 64, 512, 16)
            .at(Pages.SHADOWS, "quality").feature("shadows").enabledWhen(LightingPlan::anySun).cost(Cost.MEDIUM).format(ValueFormat.BLOCKS)
            .forcedWhen(ShadowReach::followsLand, () -> ShadowReach.shown(OptionValues.LIVE), "lightwork.tag.follows_render_distance")
            .setOnRelease().register();
    /**
     * Shadows up to the last chunk that is drawn, whatever Shadow distance says ({@link ShadowReach}). On for whoever never
     * chose: a grid ray costs much the same from far away as from near.
     */
    public static final BoolOption SHADOWS_TO_LAND_EDGE = BoolOption.builder("shadows.reach_render_distance", true)
            .at(Pages.SHADOWS, "quality").feature("shadows").enabledWhen(LightingPlan::anySun).cost(Cost.MEDIUM).register();
    public static final EnumOption<MobShadows> MOB_SHADOWS = EnumOption.builder("shadows.mobs", MobShadows.class, MobShadows.ALL)
            .at(Pages.SHADOWS, "more").feature("mob_shadows").enabledWhen(LightOptions::anyShadow).cost(Cost.MEDIUM)
            .choiceCost(MobShadows.OFF, Cost.FREE).choiceNeedsMod(MobShadows.TORCHES, RequiredMod.SODIUM)
            .detail(LightDetails::mobShadows).register();
    public static final BoolOption SHADOWS_IN_WATER = BoolOption.builder("shadows.in_water", true)
            .at(Pages.SHADOWS, "more").feature("underwater_shadows").enabledWhen(LightingPlan::anySun).cost(Cost.LOW).register();
    public static final EnumOption<FarShadows> FAR_SHADOWS = EnumOption.builder("shadows.far", FarShadows.class, FarShadows.ADVANCED)
            .at(Pages.SHADOWS, "far_terrain").feature("far_shadows").enabledWhen(LightingPlan::anySun).cost(Cost.LOW)
            .choiceCost(FarShadows.OFF, Cost.FREE).choiceCost(FarShadows.ADVANCED, Cost.HIGH).register();

    // Water

    public static final EnumOption<WaterPalette> WATER_PALETTE = EnumOption.builder("water.palette", WaterPalette.class, WaterPalette.ENHANCED)
            .at(Pages.WATER, "colour").register();
    public static final BoolOption BIOME_DEPTH_COLOUR = BoolOption.builder("water.biome_depth_colour", true)
            .at(Pages.WATER, "colour").cost(Cost.LOW).register();
    /**
     * CURRENT is shown as Simple: the sky's colours and the sun or moon by the angle of view, and no picture of the
     * world. Until 2.2.0 it also looked for the world on the screen in a few steps; the stored value keeps its name.
     */
    public static final EnumOption<ReflectionKind> REFLECTION_KIND = EnumOption.builder("water.reflection_kind",
                    ReflectionKind.class, ReflectionKind.CURRENT)
            .at(Pages.WATER, "reflections").feature("reflections").cost(Cost.LOW)
            .choiceCost(ReflectionKind.SCREEN_SPACE, Cost.MEDIUM).choiceFeature(ReflectionKind.SCREEN_SPACE, "screen_space_reflections")
            .choiceCost(ReflectionKind.RAY_TRACED, Cost.HIGH).choiceNeedsMod(ReflectionKind.RAY_TRACED, RequiredMod.SODIUM)
            .choiceFeature(ReflectionKind.RAY_TRACED, LightOptions.TRACED_REFLECTIONS_FEATURE).register();
    public static final BoolOption WATER_MIRRORS = BoolOption.builder("water.mirrors", true)
            .at(Pages.WATER, "reflections").cost(Cost.HIGH).feature("reflections").register();
    public static final BoolOption ICE_MIRRORS = BoolOption.builder("water.ice_mirrors", true)
            .at(Pages.WATER, "reflections").cost(Cost.MEDIUM).feature("reflections").register();
    public static final EnumOption<MirrorDetail> MIRROR_DETAIL = EnumOption.builder("water.mirror_detail",
                    MirrorDetail.class, MirrorDetail.BALANCED)
            .at(Pages.WATER, "reflections").feature("reflections").cost(Cost.MEDIUM)
            .choiceCost(MirrorDetail.COARSE, Cost.LOW).choiceCost(MirrorDetail.FINE, Cost.HIGH)
            .shownWhen(() -> REFLECTION_KIND.get() != ReflectionKind.CURRENT)
            .enabledWhen(values -> anyMirrors(values) && values.get(REFLECTION_KIND) != ReflectionKind.CURRENT).register();
    public static final FloatOption MIRROR_STRENGTH = FloatOption.builder("water.mirror_strength", 1.0F, 0.0F, 1.0F, 0.05F)
            .at(Pages.WATER, "reflections").feature("reflections").enabledWhen(LightworkOptions::anyMirrors).register();
    /** Puddles, glass, and blocks a resource pack or their kind says are smooth. Simple has only the sky in puddles. */
    public static final BoolOption SMOOTH_MIRRORS = BoolOption.builder("water.smooth_mirrors", true)
            .at(Pages.WATER, "reflections").feature("screen_space_reflections").cost(Cost.MEDIUM)
            .shownWhen(() -> REFLECTION_KIND.get() != ReflectionKind.CURRENT)
            .enabledWhen(values -> values.get(REFLECTION_KIND) != ReflectionKind.CURRENT).register();
    /** How far rays go before the reflection is looked for on the screen instead. */
    public static final IntOption REFLECTION_REACH = IntOption.builder("water.reflection_reach", 64, 16, 80, 16)
            .at(Pages.WATER, "reflections").feature(LightOptions.TRACED_REFLECTIONS_FEATURE).cost(Cost.MEDIUM).format(ValueFormat.BLOCKS)
            .shownWhen(() -> REFLECTION_KIND.get() == ReflectionKind.RAY_TRACED)
            .enabledWhen(values -> values.get(REFLECTION_KIND) == ReflectionKind.RAY_TRACED).register();
    public static final BoolOption EDGE_FOAM = BoolOption.builder("water.edge_foam", true)
            .at(Pages.WATER, "surface").cost(Cost.LOW).register();
    public static final BoolOption EDGE_FOAM_BLOCKS_ONLY = BoolOption.builder("water.edge_foam_blocks_only", true)
            .at(Pages.WATER, "surface").needs(EDGE_FOAM).register();
    // Bodies of water with no more water columns than this get no foam, edge or landing (water135):
    // at the default 1 a lone block of water has none.
    public static final IntOption FOAM_MIN_BLOCKS = IntOption.builder("water.foam_min_blocks", 1, 0, 16, 1)
            .at(Pages.WATER, "surface").format(ValueFormat.BLOCKS).enabledWhen(LightworkOptions::anyFoam).register();
    public static final EnumOption<FoamMotion> FOAM_MOTION = EnumOption.builder("water.foam_motion", FoamMotion.class, FoamMotion.DRIFTING)
            .at(Pages.WATER, "surface").cost(Cost.FREE).choiceCost(FoamMotion.DRIFTING, Cost.LOW)
            .enabledWhen(LightworkOptions::anyFoam).register();
    public static final BoolOption OCEAN_WAVES = BoolOption.builder("water.ocean_waves", true)
            .at(Pages.WATER, "surface").cost(Cost.LOW).register();
    // How far the swash runs up the beach in fair weather, and how thick the surf's foam lines are.
    // At 1 each draws the waves exactly as before the rows existed (0.9.7, waves097). The run-up is 2
    // by default since 1.3.1 (the owner's choice, defaults131).
    public static final FloatOption SHORE_RUN_UP = FloatOption.builder("water.shore_run_up", 2.0F, 1.0F, 2.0F, 0.25F)
            .at(Pages.WATER, "surface").needs(OCEAN_WAVES).format(ValueFormat.BLOCKS).register();
    // What the run-up looks like (swash099); Water is the clear sheet it always was. Foam in, water out
    // by default since 1.3.1 (defaults131).
    public static final EnumOption<ShoreFilm> SHORE_FILM = EnumOption.builder("water.shore_film", ShoreFilm.class, ShoreFilm.FOAM_IN_WATER_OUT)
            .at(Pages.WATER, "surface").needs(OCEAN_WAVES).register();
    public static final FloatOption WAVE_FOAM = FloatOption.builder("water.wave_foam", 1.0F, 0.25F, 2.0F, 0.05F)
            .at(Pages.WATER, "surface").needs(OCEAN_WAVES).format(ValueFormat.PERCENT).register();
    public static final BoolOption CAUSTICS = BoolOption.builder("water.caustics", true)
            .at(Pages.WATER, "surface").cost(Cost.LOW).register();
    public static final BoolOption FLOATING_LEAVES = BoolOption.builder("water.floating_leaves", true)
            .at(Pages.WATER, "surface").cost(Cost.LOW).register();
    public static final BoolOption LAVA_CRUST = BoolOption.builder("water.lava_crust", true)
            .at(Pages.WATER, "surface").cost(Cost.LOW).register();
    // Until 2.2.0 only lava under the open sky had a crust. The Nether has a row of its own, NETHER_LAVA_CRUST.
    public static final BoolOption LAVA_CRUST_UNDERGROUND = BoolOption.builder("water.lava_crust_underground", true)
            .at(Pages.WATER, "surface").needs(LAVA_CRUST).cost(Cost.LOW).register();
    public static final BoolOption UNDERWATER_BLUR = BoolOption.builder("water.underwater_blur", false)
            .at(Pages.WATER, "surface").cost(Cost.MEDIUM).register();
    public static final BoolOption LARGE_WATER_TEXTURES = BoolOption.builder("water.large_textures", true)
            .at(Pages.WATER, "large_textures").feature("large_water_textures").credit().register();
    /** For water and lava. It has the id of the water's size, which had a row beside the lava's (water.large_lava_scale). */
    public static final IntOption LARGE_TEXTURE_SCALE = IntOption.builder("water.large_water_scale", 4, 2, 8, 1)
            .at(Pages.WATER, "large_textures").feature("large_water_textures").needs(LARGE_WATER_TEXTURES)
            .format(ValueFormat.BLOCK_SQUARE).register();
    public static final EnumOption<JumpSplash> JUMP_SPLASH = EnumOption.builder("water.jump_splash", JumpSplash.class, JumpSplash.ADVANCED)
            .at(Pages.WATER, "splashes").cost(Cost.LOW).choiceCost(JumpSplash.OFF, Cost.FREE).credit().register();
    // Wakes behind boats and swimmers; the three rows share one feature, which Wakes (the mod) takes over.
    public static final BoolOption WAKES = BoolOption.builder("water.wakes", true)
            .at(Pages.WATER, "wakes").cost(Cost.LOW).feature("water.wakes").credit().register();
    public static final FloatOption WAKE_STRENGTH = FloatOption.builder("water.wake_strength", 1.0F, 0.25F, 2.0F, 0.05F)
            .at(Pages.WATER, "wakes").feature("water.wakes").needs(WAKES).format(ValueFormat.PERCENT).register();
    public static final BoolOption WAKE_FOAM = BoolOption.builder("water.wake_foam", true)
            .at(Pages.WATER, "wakes").feature("water.wakes").needs(WAKES).register();

    // Vegetation

    public static final BoolOption SWAY_GRASS = BoolOption.builder("vegetation.sway_grass", true)
            .at(Pages.VEGETATION, "sway").cost(Cost.LOW).feature("sway").register();
    public static final BoolOption SWAY_PLANTS = BoolOption.builder("vegetation.sway_plants", true)
            .at(Pages.VEGETATION, "sway").cost(Cost.LOW).feature("sway").register();
    public static final BoolOption SWAY_LEAVES = BoolOption.builder("vegetation.sway_leaves", true)
            .at(Pages.VEGETATION, "sway").cost(Cost.MEDIUM).feature("sway").register();
    // Its own feature: lanterns need neither a vertex's corner nor its material, so they swing wherever
    // Lightwork's terrain shaders run (before 26.4 the plants also needed draw parameters without Sodium).
    public static final BoolOption SWAY_LANTERNS = BoolOption.builder("vegetation.sway_lanterns", true)
            .at(Pages.VEGETATION, "sway").cost(Cost.LOW).feature("vegetation.sway_lanterns").credit().register();
    public static final BoolOption GROUND_LEAVES = BoolOption.builder("vegetation.ground_leaves", true)
            .at(Pages.VEGETATION, "forest_floor").cost(Cost.LOW).register();

    // Particles

    public static final EnumOption<ParticleDensity> PARTICLE_DENSITY = EnumOption.builder("particles.density",
                    ParticleDensity.class, ParticleDensity.FULL)
            .at(Pages.PARTICLES, "particles").feature("particles").cost(Cost.MEDIUM)
            .choiceCost(ParticleDensity.SPARSE, Cost.LOW).choiceCost(ParticleDensity.OFF, Cost.FREE).register();
    // Snow and sand sprites (particles.snow_sand_sprites) was a row here until 2.0.0-alpha.4: every particle's
    // pixels now have the size of the resource pack's. A saved value stays in the file, unread.
    public static final BoolOption FIREFLY_SWARMS = ambient("firefly_swarms");
    // Two rows since water-124 (the owner: "turn down the dust, but make it the same level of commonness
    // in the underground areas ... and about 1/4 as common on the surface"), in place of the Dust specks
    // switch (particles.dust, left in the file unread); ConfigMigrations carries a saved Off over to both.
    public static final EnumOption<DustAmount> DUST_ABOVE_GROUND = dust("dust_above_ground", DustAmount.CLEAN);
    public static final EnumOption<DustAmount> DUST_BELOW_GROUND = dust("dust_below_ground", DustAmount.DUSTY);
    public static final BoolOption POLLEN = ambient("pollen");
    public static final BoolOption SPORES = ambient("spores");
    // Its own feature rather than the ambient rows': with Falling Leaves (the mod) installed only this row steps aside.
    public static final BoolOption FALLING_LEAVES = BoolOption.builder("particles.falling_leaves", true)
            .at(Pages.PARTICLES, "ambient").cost(Cost.LOW).feature("particles.falling_leaves").credit()
            .enabledWhen(LightworkOptions::particlesOn).register();
    public static final BoolOption ENHANCED_FIRE = BoolOption.builder("particles.enhanced_fire", true)
            .at(Pages.PARTICLES, "enhanced").cost(Cost.LOW).enabledWhen(LightworkOptions::particlesOn).register();
    public static final BoolOption EMBER_VEINS = BoolOption.builder("particles.ember_veins", true)
            .at(Pages.PARTICLES, "enhanced").cost(Cost.LOW).needs(ENHANCED_FIRE).enabledWhen(LightworkOptions::particlesOn).register();
    public static final BoolOption BURN_MARKS = BoolOption.builder("particles.burn_marks", true)
            .at(Pages.PARTICLES, "enhanced").cost(Cost.LOW).needs(ENHANCED_FIRE).enabledWhen(LightworkOptions::particlesOn).register();
    public static final BoolOption ENHANCED_WATER = BoolOption.builder("particles.enhanced_water", true)
            .at(Pages.PARTICLES, "enhanced").cost(Cost.LOW).enabledWhen(LightworkOptions::particlesOn).register();

    // Weather and events. The page reads Rain and snow, Storms (each storm type under its own
    // sub-heading), Weather details and Sky events; rows keep the order they
    // are registered in, so each section's rows are registered together.

    public static final EnumOption<PrecipitationLook> PRECIPITATION = EnumOption.builder("weather.precipitation",
                    PrecipitationLook.class, PrecipitationLook.LIGHTWORK)
            .at(Pages.WEATHER, "rain_snow").cost(Cost.MEDIUM)
            .choiceCost(PrecipitationLook.VANILLA, Cost.FREE).choiceCost(PrecipitationLook.VANILLA_PLUS, Cost.LOW).register();
    public static final EnumOption<WeatherDensity> WEATHER_DENSITY = EnumOption.builder("weather.density",
                    WeatherDensity.class, WeatherDensity.MEDIUM)
            .at(Pages.WEATHER, "rain_snow").cost(Cost.MEDIUM).choiceCost(WeatherDensity.LIGHT, Cost.LOW)
            .choiceCost(WeatherDensity.HEAVY, Cost.HIGH).choiceCost(WeatherDensity.DENSE, Cost.HIGH).register();
    public static final EnumOption<SpawnDistance> WEATHER_DISTANCE = distance("weather.distance", Pages.WEATHER, "rain_snow");
    public static final EnumOption<DistanceFill> WEATHER_DISTANCE_FILL = distanceFill("weather.distance_fill", Pages.WEATHER,
            "rain_snow", WEATHER_DISTANCE);
    // Since 1.3.7 the rain and snow mist alone, and rain's share of the mist banks: the haze's
    // thickening in the rain went to the haze (the owner's mist decision, 2026-11-24).
    public static final BoolOption RAIN_MIST = BoolOption.builder("weather.rain_mist", true)
            .at(Pages.WEATHER, "rain_snow").cost(Cost.LOW).register();
    // Mist style (weather.mist_style, 0.9.7) chose between 3D puffs, the Mist field and Classic
    // billboards until 1.3.7, when the puffs and billboards went and the Mist field became the only
    // way mist is drawn; a saved value stays in the file, unread. Mist distance and Mist layers are on
    // the Fog page since 1.3.7: see MIST_DISTANCE there.
    public static final BoolOption STORM_ATMOSPHERE = BoolOption.builder("weather.storm_atmosphere", true)
            .at(Pages.WEATHER, "storms").cost(Cost.MEDIUM).credit().register();
    // New in 0.9.9 (storm099). Both are drawn by Lightwork alone, so they need neither particles nor Storm atmosphere.
    public static final BoolOption CLOUD_LIGHTNING = BoolOption.builder("weather.cloud_lightning", true)
            .at(Pages.WEATHER, "storms").feature("lightning").cost(Cost.LOW).credit().register();
    public static final BoolOption BRANCHING_LIGHTNING = BoolOption.builder("weather.branching_lightning", true)
            .at(Pages.WEATHER, "storms").feature("lightning").cost(Cost.LOW).credit().register();
    private static final Map<StormType, StormRows> STORMS = registerStorms();
    public static final BoolOption RAIN_DRIPS = BoolOption.builder("weather.rain_drips", true)
            .at(Pages.WEATHER, "details").cost(Cost.LOW).credit()
            .enabledWhen(LightworkOptions::particlesOn).register();
    public static final BoolOption WALL_STREAKS = BoolOption.builder("weather.wall_streaks", true)
            .at(Pages.WEATHER, "details").cost(Cost.LOW).credit()
            .enabledWhen(LightworkOptions::particlesOn).register();
    // New in 0.9.9 (rain099): a shader effect on the land, so it needs neither particles nor Rain and snow.
    public static final BoolOption PUDDLES = BoolOption.builder("weather.puddles", true)
            .at(Pages.WEATHER, "details").cost(Cost.LOW).register();
    // Snowy leaves and ground (weather.snowy_leaves), new in 0.9.9 beside the puddles, is a choice on
    // the Visual Snow page since visual-snow-120: see SNOWY_LEAVES there.
    public static final BoolOption DRIFTING_SAND = BoolOption.builder("weather.drifting_sand", true)
            .at(Pages.WEATHER, "details").cost(Cost.LOW).register();
    // Split from Drifting sand in 1.3.7, which keeps the grains: the low drifts of dust the Mist field
    // draws over sandy ground. ConfigMigrations starts it from Drifting sand's saved value.
    public static final BoolOption SAND_DRIFTS = BoolOption.builder("weather.sand_drifts", true)
            .at(Pages.WEATHER, "details").cost(Cost.LOW).register();
    public static final BoolOption SANDSTORMS = BoolOption.builder("weather.sandstorms", true)
            .at(Pages.WEATHER, "details").cost(Cost.MEDIUM).register();
    // New in the snow round (visual snowlogging): one master switch and a row per item, each on once
    // the master is. The master was off by default so the picture and the cost stayed as they were;
    // on since 1.3.1, the owner's choice (defaults131). None of it places a block; the snow depth
    // itself is Almanac's setting.
    // A page of its own since far-snow-115 (the owner: "make all of the visual snow options its own
    // section"), under the same saved names; More snow in snowstorms, falling snow, stays on the Weather page.
    public static final BoolOption VISUAL_SNOW = BoolOption.builder("weather.visual_snow", true)
            .at(Pages.VISUAL_SNOW, "visual_snow").feature("visual_snow").cost(Cost.MEDIUM).register();
    public static final BoolOption SNOW_ON_BLOCKS = BoolOption.builder("weather.visual_snow.blocks", true)
            .at(Pages.VISUAL_SNOW, "visual_snow/on_blocks").feature("visual_snow").needs(VISUAL_SNOW).cost(Cost.MEDIUM).credit().register();
    public static final BoolOption SNOW_DRIPS = BoolOption.builder("weather.visual_snow.drips", true)
            .at(Pages.VISUAL_SNOW, "visual_snow/on_blocks").feature("visual_snow").needs(VISUAL_SNOW).cost(Cost.LOW).credit().register();
    public static final BoolOption SNOW_UNDER_TREES = BoolOption.builder("weather.visual_snow.under_trees", true)
            .at(Pages.VISUAL_SNOW, "visual_snow/sheltered").feature("visual_snow").needs(VISUAL_SNOW).cost(Cost.LOW).register();
    public static final BoolOption SNOW_UNDER_OVERHANGS = BoolOption.builder("weather.visual_snow.under_overhangs", true)
            .at(Pages.VISUAL_SNOW, "visual_snow/sheltered").feature("visual_snow").needs(VISUAL_SNOW).cost(Cost.LOW).register();
    public static final BoolOption SNOWY_GRASS = BoolOption.builder("weather.visual_snow.grass", true)
            .at(Pages.VISUAL_SNOW, "visual_snow/plants").feature("visual_snow").needs(VISUAL_SNOW).cost(Cost.FREE).register();
    // One row since visual-snow-120 (the owner: "lets give an option for snowy tops vs whole snowy
    // leaves"): Snowy leaves and ground's switch and the leaves' look (weather.visual_snow.leaves,
    // left in the file unread) became this choice under the switch's saved name; ConfigMigrations
    // carries both over. It doesn't need the Visual snow switch, as the switch never did, so since
    // 1.3.7 it has a section of its own after the switch's rather than a place under it.
    public static final EnumOption<SnowyLeavesLook> SNOWY_LEAVES = EnumOption.builder("weather.snowy_leaves",
                    SnowyLeavesLook.class, SnowyLeavesLook.WHOLE)
            .at(Pages.VISUAL_SNOW, "snowy_leaves").cost(Cost.LOW).choiceCost(SnowyLeavesLook.OFF, Cost.FREE)
            .credit().register();
    public static final BoolOption MORE_SNOWFLAKES = BoolOption.builder("weather.visual_snow.more_flakes", true)
            .at(Pages.WEATHER, "details").feature("visual_snow").needs(VISUAL_SNOW).cost(Cost.LOW)
            .enabledWhen(LightworkOptions::particlesOn).register();
    // Snow on far terrain (weather.visual_snow.far) was a row here until far-snow-115; it is far
    // terrain's own now (FarLandSettings.farSnow), under the same name, so a saved value carries over.
    // Weather on glass follows its own row only, whatever Rain and snow is set to (decide16). Frost and snow
    // (weather.glass_frost) and dust (weather.glass_dust) had a row each under it until 2.2.0. Breath on glass
    // (weather.glass_breath) was removed in 0.1.6 and Rain on glass (weather.glass_style) in 0.1.7,
    // when rain on glass became the wall streaks; a saved value stays in the file, unread. So does that of
    // Glass weather detail (weather.glass_detail), gone in 2.0.0-alpha.4: the pixels are the glass texture's.
    public static final BoolOption GLASS_WEATHER = BoolOption.builder("weather.glass", true)
            .at(Pages.WEATHER, "details").feature("glass_weather").cost(Cost.LOW).credit().register();
    public static final BoolOption POLAR_LIGHTS = BoolOption.builder("weather.polar_lights", true)
            .at(Pages.WEATHER, "events").cost(Cost.LOW).register();
    public static final BoolOption METEOR_NIGHTS = BoolOption.builder("weather.meteor_nights", true)
            .at(Pages.WEATHER, "events").register();
    public static final BoolOption RAINBOWS = BoolOption.builder("weather.rainbows", true)
            .at(Pages.WEATHER, "events").credit().register();
    public static final BoolOption FAR_FIREWORKS = BoolOption.builder("weather.far_fireworks", true)
            .at(Pages.WEATHER, "events").register();

    // Enchantment outlines

    public static final BoolOption OUTLINES = BoolOption.builder("outlines.enabled", true)
            .at(Pages.OUTLINES, "outlines").cost(Cost.LOW).feature("outlines").register();
    public static final EnumOption<GlowColour> OUTLINE_COLOUR = EnumOption.builder("outlines.colour", GlowColour.class, GlowColour.ENCHANT)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    public static final FloatOption OUTLINE_INTENSITY = FloatOption.builder("outlines.intensity", 1.0F, 0.0F, 2.0F, 0.05F)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    public static final IntOption OUTLINE_SIZE = IntOption.builder("outlines.size", 10, 1, 20, 1)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    public static final FloatOption OUTLINE_SATURATION = FloatOption.builder("outlines.saturation", 0.8F, 0.0F, 1.0F, 0.05F)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    /** 0 is a crisp solid line, 0.5 the original soft glow, 1 twice as soft as that. */
    public static final FloatOption OUTLINE_DIFFUSION = FloatOption.builder("outlines.diffusion", 0.5F, 0.0F, 1.0F, 0.05F)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    public static final BoolOption OUTLINE_WORN_ARMOUR = BoolOption.builder("outlines.worn_armour", true)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).cost(Cost.LOW).register();
    /** Hides vanilla's shimmer on the items and armour that get an outline; the outline stays. */
    public static final BoolOption OUTLINE_HIDE_SHIMMER = BoolOption.builder("outlines.hide_shimmer", true)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    /** Trimmed armour glows in its trim material's colour instead of the glow colour. */
    public static final BoolOption OUTLINE_TRIM_COLOURS = BoolOption.builder("outlines.trim_colours", true)
            .at(Pages.OUTLINES, "outlines").feature("outlines").needs(OUTLINES).register();
    /** The same outline around enchanted items in the hotbar and on screens. Off, they have the game's own look. */
    public static final BoolOption OUTLINES_IN_MENUS = BoolOption.builder("outlines.menus", true)
            .at(Pages.OUTLINES, "outlines").feature("menu_outlines").needs(OUTLINES).cost(Cost.LOW).register();
    public static final FloatOption OUTLINE_MENU_SIZE = FloatOption.builder("outlines.menu_size", 1.0F, 0.25F, 3.0F, 0.05F)
            .at(Pages.OUTLINES, "outlines").feature("menu_outlines").needs(OUTLINES_IN_MENUS).register();

    // 3D details: flat layers and pictures that get a thickness

    public static final BoolOption SHAPED_WORN_ARMOUR = BoolOption.builder("shapes.worn_armour", false)
            .at(Pages.SHAPES, "worn").feature("shapes").cost(Cost.MEDIUM).register();
    /** Saddles, horse and wolf armour, harnesses, carpets and collars. */
    public static final BoolOption SHAPED_ANIMAL_GEAR = BoolOption.builder("shapes.animal_gear", false)
            .at(Pages.SHAPES, "worn").feature("shapes").cost(Cost.LOW).register();
    /** Villagers' clothes, the rags of strays, bogged and drowned, and the wool of sheep. */
    public static final BoolOption SHAPED_CLOTHING = BoolOption.builder("shapes.clothing", false)
            .at(Pages.SHAPES, "worn").feature("shapes").cost(Cost.MEDIUM).register();
    /** 3D Skin Layers has this to itself where it is installed (MatchingMods). */
    public static final BoolOption SHAPED_PLAYER_SKINS = BoolOption.builder("shapes.player_skins", false)
            .at(Pages.SHAPES, "worn").feature("shapes").cost(Cost.LOW).credit().register();
    /** Past where the game draws the layer, which already stands out from the body by a quarter of a pixel or more. */
    public static final FloatOption SHAPED_LAYER_THICKNESS = FloatOption.builder("shapes.layer_thickness", 0.5F, 0.0F, 2.0F, 0.25F)
            .at(Pages.SHAPES, "worn").feature("shapes").format(ValueFormat.PIXELS).register();
    public static final IntOption SHAPED_LAYER_DISTANCE = IntOption.builder("shapes.distance", 32, 8, 128, 8)
            .at(Pages.SHAPES, "worn").feature("shapes").format(ValueFormat.BLOCKS).register();
    /** The heavy core on the handle in the mace's picture. */
    public static final BoolOption SHAPED_MACE = BoolOption.builder("shapes.mace", false)
            .at(Pages.SHAPES, "held").feature("shapes").cost(Cost.LOW).register();
    public static final BoolOption SHAPED_LADDERS = BoolOption.builder("shapes.ladders", false)
            .at(Pages.SHAPES, "blocks").feature("shapes").cost(Cost.LOW).register();
    public static final BoolOption SHAPED_RAILS = BoolOption.builder("shapes.rails", false)
            .at(Pages.SHAPES, "blocks").feature("shapes").cost(Cost.LOW).register();
    public static final BoolOption SHAPED_SUGAR_CANE = BoolOption.builder("shapes.sugar_cane", false)
            .at(Pages.SHAPES, "blocks").feature("shapes").cost(Cost.MEDIUM).register();
    /** Everything else that is a flat picture of a solid thing (FlatBlock). */
    public static final BoolOption SHAPED_FLAT_BLOCKS = BoolOption.builder("shapes.flat_blocks", false)
            .at(Pages.SHAPES, "blocks").feature("shapes").cost(Cost.MEDIUM).register();
    /** Not for rails, which are as high as minecarts expect them. */
    public static final FloatOption SHAPED_BLOCK_THICKNESS = FloatOption.builder("shapes.block_thickness", 1.0F, 0.5F, 2.0F, 0.25F)
            .at(Pages.SHAPES, "blocks").feature("shapes").format(ValueFormat.PERCENT).register();
    /** What the game has nothing of at all (Growth), each with how many of the places where it could be have it. */
    public static final BoolOption CACTUS_ARMS = BoolOption.builder("shapes.cactus_arms", false)
            .at(Pages.SHAPES, "trees").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption CACTUS_ARMS_AMOUNT = FloatOption.builder("shapes.cactus_arms_amount", 0.70F, 0.10F, 1.00F, 0.05F)
            .at(Pages.SHAPES, "trees").feature("shapes").needs(CACTUS_ARMS).format(ValueFormat.PERCENT).register();
    public static final BoolOption TREE_BRANCHES = BoolOption.builder("shapes.branches", false)
            .at(Pages.SHAPES, "trees").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption TREE_BRANCHES_AMOUNT = FloatOption.builder("shapes.branches_amount", 0.25F, 0.05F, 0.60F, 0.05F)
            .at(Pages.SHAPES, "trees").feature("shapes").needs(TREE_BRANCHES).format(ValueFormat.PERCENT).register();
    public static final BoolOption TREE_ROOTS = BoolOption.builder("shapes.roots", false)
            .at(Pages.SHAPES, "trees").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption TREE_ROOTS_AMOUNT = FloatOption.builder("shapes.roots_amount", 0.65F, 0.10F, 1.00F, 0.05F)
            .at(Pages.SHAPES, "trees").feature("shapes").needs(TREE_ROOTS).format(ValueFormat.PERCENT).register();
    public static final BoolOption TREE_KNOTS = BoolOption.builder("shapes.knots", false)
            .at(Pages.SHAPES, "trees").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption TREE_KNOTS_AMOUNT = FloatOption.builder("shapes.knots_amount", 0.15F, 0.05F, 0.40F, 0.05F)
            .at(Pages.SHAPES, "trees").feature("shapes").needs(TREE_KNOTS).format(ValueFormat.PERCENT).register();
    public static final BoolOption TREE_FUNGI = BoolOption.builder("shapes.fungi", false)
            .at(Pages.SHAPES, "trees").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption TREE_FUNGI_AMOUNT = FloatOption.builder("shapes.fungi_amount", 0.10F, 0.02F, 0.30F, 0.02F)
            .at(Pages.SHAPES, "trees").feature("shapes").needs(TREE_FUNGI).format(ValueFormat.PERCENT).register();
    /** Fallen ones, under a tree. */
    public static final BoolOption TREE_TWIGS = BoolOption.builder("shapes.twigs", false)
            .at(Pages.SHAPES, "trees").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption TREE_TWIGS_AMOUNT = FloatOption.builder("shapes.twigs_amount", 0.10F, 0.02F, 0.30F, 0.02F)
            .at(Pages.SHAPES, "trees").feature("shapes").needs(TREE_TWIGS).format(ValueFormat.PERCENT).register();
    public static final BoolOption PEBBLES = BoolOption.builder("shapes.pebbles", false)
            .at(Pages.SHAPES, "ground").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption PEBBLES_AMOUNT = FloatOption.builder("shapes.pebbles_amount", 0.06F, 0.01F, 0.20F, 0.01F)
            .at(Pages.SHAPES, "ground").feature("shapes").needs(PEBBLES).format(ValueFormat.PERCENT).register();
    /** Moss under moss, roots under soil. */
    public static final BoolOption HANGING_THREADS = BoolOption.builder("shapes.hanging_threads", false)
            .at(Pages.SHAPES, "ground").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption HANGING_THREADS_AMOUNT = FloatOption.builder("shapes.hanging_threads_amount", 0.25F, 0.05F, 0.60F, 0.05F)
            .at(Pages.SHAPES, "ground").feature("shapes").needs(HANGING_THREADS).format(ValueFormat.PERCENT).register();
    public static final BoolOption COBWEB_CORNERS = BoolOption.builder("shapes.cobweb_corners", false)
            .at(Pages.SHAPES, "ground").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption COBWEB_CORNERS_AMOUNT = FloatOption.builder("shapes.cobweb_corners_amount", 0.20F, 0.05F, 0.60F, 0.05F)
            .at(Pages.SHAPES, "ground").feature("shapes").needs(COBWEB_CORNERS).format(ValueFormat.PERCENT).register();
    /** Not the game's icicle block, which is several times as large. */
    public static final BoolOption SMALL_ICICLES = BoolOption.builder("shapes.small_icicles", false)
            .at(Pages.SHAPES, "ground").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption SMALL_ICICLES_AMOUNT = FloatOption.builder("shapes.small_icicles_amount", 0.35F, 0.05F, 0.80F, 0.05F)
            .at(Pages.SHAPES, "ground").feature("shapes").needs(SMALL_ICICLES).format(ValueFormat.PERCENT).register();
    /** Barnacles and sea stars. */
    public static final BoolOption SEA_LIFE = BoolOption.builder("shapes.sea_life", false)
            .at(Pages.SHAPES, "ground").feature("shapes").cost(Cost.LOW).register();
    public static final FloatOption SEA_LIFE_AMOUNT = FloatOption.builder("shapes.sea_life_amount", 0.08F, 0.01F, 0.25F, 0.01F)
            .at(Pages.SHAPES, "ground").feature("shapes").needs(SEA_LIFE).format(ValueFormat.PERCENT).register();

    // Dimensions: the Nether and the End (modded dimensions are in DimensionOptions)

    // New in 1.3.7, split from Dust specks (Below ground since 1.2.4), which keeps the ash and embers:
    // basalt deltas' haze, drawn by the Mist field. ConfigMigrations starts it on unless Below ground was Off.
    public static final BoolOption NETHER_ASH_HAZE = BoolOption.builder("dimensions.nether.ash_haze", true)
            .at(Pages.DIMENSIONS, "nether").cost(Cost.LOW).register();
    // Also listed beside Lava crust on the Water page (SettingsLayout). It doesn't follow Crust underground.
    public static final BoolOption NETHER_LAVA_CRUST = BoolOption.builder("dimensions.nether.lava_crust", true)
            .at(Pages.DIMENSIONS, "nether").needs(LAVA_CRUST).cost(Cost.LOW).register();
    public static final BoolOption END_HAZE = end("haze", Cost.LOW);
    public static final BoolOption END_SKY_GLOW = end("sky_glow", Cost.LOW);
    public static final BoolOption END_TINT = end("tint", Cost.FREE);
    public static final BoolOption END_MOTES = end("motes", Cost.LOW);
    // New in 1.3.7, split from Motes, which keeps the motes and specks: the low mist over the islands,
    // drawn by the Mist field. ConfigMigrations starts it from Motes' saved value.
    public static final BoolOption END_MIST = end("mist", Cost.LOW);

    // Pixel lock: only the light sunbeams leave can be smooth, with a switch beside the effect's other
    // rows. Every other effect is always locked to the pixels of the resource
    // pack. The ids keep the general. prefix they were saved under; general.pixel_lock itself, which
    // switched all of them, and its .caustics, .water_surface and .glint are gone (ConfigMigrations).

    // Shadows are always locked: a grid ray starts in the middle of the texel under its pixel, and general.pixel_lock.shadows,
    // which could switch that off, is gone.

    // Grid rays are one ray for each pixel. Soft edges come from a blur over the picture of what the sun's and the
    // moon's rays found (render.gridrays.ShadowMaskPass), or from the ray itself, which answers how closely it passed
    // what it didn't meet (grid_rays.glsl) and is what makes a lamp's shadows soft. shadows.soften_edges, a switch
    // for the one or the other in earlier builds, shadows.softer_with_distance and shadows.blur_order are gone; a
    // file keeps them unread, and ConfigMigrations reads the switch once.

    public static final EnumOption<ShadowEdges> SHADOW_EDGES = EnumOption.builder("shadows.edge_softening",
                    ShadowEdges.class, ShadowEdges.BLUR)
            .at(Pages.SHADOWS, "shadows").feature("shadows").cost(Cost.LOW).enabledWhen(LightOptions::anyShadow).register();
    /** The sun's and the moon's rays are sent once the world is drawn and answer in the next frame (render.gridrays.ShadowMaskPass). */
    public static final BoolOption REUSE_LAST_FRAME = BoolOption.builder("shadows.reuse_last_frame", false)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightOptions::anyShadow).register();
    /** How much of the screen those rays are sent for in one frame; the rest keeps its answer. */
    public static final EnumOption<ShadowRefresh> SHADOW_REFRESH = EnumOption.builder("shadows.refresh",
                    ShadowRefresh.class, ShadowRefresh.EVERY_FRAME)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightOptions::anyShadow).register();

    /**
     * How many pixels of the screen share one ray to the sun or moon: one, four or sixteen. Below Full the rays are sent
     * once the world is drawn, as with Reuse last frame, since only then is there a picture that can be smaller.
     */
    public static final EnumOption<EffectResolution> SUN_SHADOW_RESOLUTION = EnumOption.builder("shadows.sun_resolution",
                    EffectResolution.class, EffectResolution.FULL)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightingPlan::gridSunShadows).register();
    /**
     * Half and Quarter of {@link #SUN_SHADOW_RESOLUTION} are of the window's size and not of what the world is drawn in with
     * a Render scale below 100%. Only there where that makes a difference.
     */
    public static final BoolOption SUN_RESOLUTION_BY_WINDOW = BoolOption.builder("shadows.sun_resolution_by_window", false)
            .at(Pages.SHADOWS, "shadows").feature("shadows")
            .enabledWhen(values -> LightingPlan.gridSunShadows(values) && values.get(LightworkOptions.UPSCALING) != Upscaling.OFF
                && values.get(LightworkOptions.SUN_SHADOW_RESOLUTION) != EffectResolution.FULL).register();

    // The lamps' shadow rays, which their pass over the screen sends (the lighting module's LampRays, through GridRays.torchShadows).
    // The four rows were the trial rows trials.torch.* of the torch shadow trial jars; ConfigMigrations carries a
    // value a player set there over.

    /** How many pixels of the screen share one answer of the lamps' rays: one, four or sixteen. */
    public static final EnumOption<EffectResolution> TORCH_SHADOW_RESOLUTION = EnumOption.builder("shadows.torch_resolution",
                    EffectResolution.class, EffectResolution.QUARTER)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightingPlan::torchShadows).register();
    /**
     * The same choice as {@link #SHADOW_EDGES} for the lamps' shadows on blocks: their shader reads what the pass found
     * around a pixel as well. Off unless chosen, as it reads four places more for every lamp at every pixel.
     */
    public static final EnumOption<ShadowEdges> TORCH_SHADOW_EDGES = EnumOption.builder("shadows.torch_edge_softening",
                    ShadowEdges.class, ShadowEdges.OFF)
            .at(Pages.SHADOWS, "shadows").feature("shadows").cost(Cost.LOW).enabledWhen(LightingPlan::torchShadows).register();
    /**
     * How far apart the places are that a soft edge is made from, for the sun's blur and the lamps' alike, and with that
     * how wide the edge is. In steps of a quarter, each of which is a whole pixel for the lamps.
     */
    public static final FloatOption SHADOW_BLUR_REACH = FloatOption.builder("shadows.blur_reach", 1.0F, 0.25F, 4.0F, 0.25F)
            .at(Pages.SHADOWS, "shadows").feature("shadows").enabledWhen(LightworkOptions::softensAnyShadow).register();
    /** With Shadow refresh on Half or Quarter, the lamps' rays are spread over twice as many frames as the sun's. */
    public static final BoolOption TORCH_SLOWER_TURNS = BoolOption.builder("lights.torch_slower_turns", true)
            .at(Pages.SHADOWS, "fine_tuning").feature("shadows").enabledWhen(LightingPlan::torchShadows).register();
    /**
     * No ray for light too faint to show, plants wait their turn under Shadow refresh, and on Half and Quarter the
     * pixels of a block's texel share one answer. None is meant to be seen.
     */
    public static final BoolOption TORCH_MISC_OPTIMIZATIONS = BoolOption.builder("lights.torch_misc_optimizations", true)
            .at(Pages.SHADOWS, "fine_tuning").feature("shadows").enabledWhen(LightingPlan::torchShadows).register();
    /** Mobs are lit with what the rays for the whole screen found, where each of their pixels would send a ray to every torch. */
    public static final BoolOption MOBS_SHARE_TORCH_RAYS = BoolOption.builder("lights.mobs_share_torch_rays", true)
            .at(Pages.SHADOWS, "fine_tuning").feature("shadows").enabledWhen(LightingPlan::torchShadows).register();
    /** Torches near each other cast one shadow instead of one each. */
    public static final EnumOption<SharedTorchShadows> SHARE_TORCH_SHADOWS = EnumOption.builder("lights.share_torch_shadows",
                    SharedTorchShadows.class, SharedTorchShadows.BLOCKS_5)
            .at(Pages.SHADOWS, "fine_tuning").feature("shadows").enabledWhen(LightingPlan::torchShadows).register();
    /** Whether the lamps' light on blocks is worked out for every pixel or once for two by two, where the graphics card can do that. */
    public static final EnumOption<TorchLightResolution> TORCH_LIGHT_RESOLUTION = EnumOption.builder("lights.torch_light_resolution",
                    TorchLightResolution.class, TorchLightResolution.HALF)
            .at(Pages.SHADOWS, "fine_tuning").feature("torch_light_resolution").enabledWhen(LightingPlan::torchShadows).register();
    /** How many lamps send a shadow ray at a pixel. It changes the picture where more than that reach a spot, so it is the last row. */
    public static final EnumOption<TorchShadowCulling> TORCH_SHADOW_CULLING = EnumOption.builder("lights.torch_shadow_culling",
                    TorchShadowCulling.class, TorchShadowCulling.LAMPS_32)
            .at(Pages.SHADOWS, "fine_tuning").feature("shadows").enabledWhen(LightingPlan::torchShadows).register();

    public static final BoolOption PIXEL_LOCK_SUNBEAMS = BoolOption.builder("general.pixel_lock.sunbeams", true)
            .at(Pages.LIGHTING, "light_rays").feature("pixel_lock").register();

    // Colour controls added in 0.1.5, each at the end of its section.

    /**
     * The curve the final picture goes through. Vanilla-friendly leaves everything below the
     * brightest tones exactly as it is; the others are Lightwork's takes on well-known film curves.
     */
    public enum ToneCurve { VANILLA_FRIENDLY, ACES, AGX, HABLE }

    public static final EnumOption<ToneCurve> TONE_CURVE = EnumOption.builder("colour_grade.tone_curve", ToneCurve.class,
                    ToneCurve.VANILLA_FRIENDLY)
            .at(Pages.COLOUR_GRADING, "grading").feature("colour_grading").cost(Cost.LOW)
            .choiceCost(ToneCurve.VANILLA_FRIENDLY, Cost.FREE).register();
    /** How much of each biome's own haze colour shows: 0 is the plain temperate haze everywhere, 1 the biomes' colours. */
    public static final FloatOption BIOME_HAZE_TINT = FloatOption.builder("fog.biome_haze_tint", 1.0F, 0.0F, 1.0F, 0.05F)
            .at(Pages.FOG, "fog").feature("atmospheric_fog")
            .enabledWhen(values -> values.get(LightworkOptions.FOG_LOOK) == FogLook.HAZE).register();
    /** The warm glow toward a low sun and the haze's warming around sunrise and sunset; 1 is the built-in look. */
    public static final FloatOption SUN_GLOW = FloatOption.builder("fog.sun_glow", 1.0F, 0.0F, 2.0F, 0.05F)
            .at(Pages.FOG, "fog").feature("atmospheric_fog")
            .enabledWhen(values -> values.get(LightworkOptions.FOG_LOOK) == FogLook.HAZE).register();

    // Particle distance. Registered last, so its rows come at the end of the Particles section.

    public static final EnumOption<SpawnDistance> PARTICLE_DISTANCE = distance("particles.distance", Pages.PARTICLES, "particles");
    public static final EnumOption<DistanceFill> PARTICLE_DISTANCE_FILL = distanceFill("particles.distance_fill", Pages.PARTICLES,
            "particles", PARTICLE_DISTANCE);

    /** Loads the class, which registers every option. */
    public static void init() {
        LightOptions.init();
        OptimizationOptions.init();
        DimensionOptions.init();
    }

    // Shadow access

    /** Whether there is a soft edge that {@link #SHADOW_BLUR_REACH} could widen. */
    private static boolean softensAnyShadow(OptionValues values) {
        return LightOptions.anyShadow(values) && values.get(SHADOW_EDGES) == ShadowEdges.BLUR
            || LightingPlan.torchShadows(values) && values.get(TORCH_SHADOW_EDGES) == ShadowEdges.BLUR;
    }

    // Storm access

    /** A storm type's two rows: how thick its fog is and whether it brings its mist or dust. */
    public record StormRows(EnumOption<StormFog> fog, EnumOption<StormClouds> clouds) {
    }

    public static StormRows storm(StormType type) {
        return STORMS.get(type);
    }

    // Colour grading access

    /** The grade sliders for one time of day. */
    public static ColourGrade grade(GradeTime time) {
        return GRADES.get(time);
    }

    public static GradeTime editedGradeTime() {
        return editedGradeTime;
    }

    public static void editGradeTime(GradeTime time) {
        editedGradeTime = time == GradeTime.ALL_DAY ? GradeTime.DAWN : time;
    }

    /**
     * One time of day's grade. Percent sliders are fractions around 0 (or 1 for the channel
     * strengths); hues are degrees; exposure is in stops.
     */
    public record ColourGrade(GradeTime time, FloatOption exposure, FloatOption contrast, FloatOption shadows,
                              FloatOption midtones, FloatOption highlights, FloatOption saturation, FloatOption vibrance,
                              FloatOption hueShift, FloatOption temperature, FloatOption tint,
                              FloatOption redStrength, FloatOption greenStrength, FloatOption blueStrength,
                              FloatOption redHue, FloatOption greenHue, FloatOption blueHue) {

        public List<FloatOption> sliders() {
            return List.of(exposure, contrast, shadows, midtones, highlights, saturation, vibrance, hueShift, temperature,
                    tint, redStrength, greenStrength, blueStrength, redHue, greenHue, blueHue);
        }
    }

    private static Map<GradeTime, ColourGrade> registerGrades() {
        Map<GradeTime, ColourGrade> grades = new EnumMap<>(GradeTime.class);
        for (GradeTime time : GradeTime.values()) {
            List<FloatOption> sliders = new ArrayList<>();
            sliders.add(gradeSlider(time, "exposure", 0.0F, -2.0F, 2.0F, 0.05F, ValueFormat.STOPS));
            for (String name : new String[] {"contrast", "shadows", "midtones", "highlights", "saturation", "vibrance"}) {
                sliders.add(gradeSlider(time, name, 0.0F, -1.0F, 1.0F, 0.01F, ValueFormat.SIGNED_PERCENT));
            }
            sliders.add(gradeSlider(time, "hue_shift", 0.0F, -180.0F, 180.0F, 1.0F, ValueFormat.DEGREES));
            sliders.add(gradeSlider(time, "temperature", 0.0F, -1.0F, 1.0F, 0.01F, ValueFormat.SIGNED_PERCENT));
            sliders.add(gradeSlider(time, "tint", 0.0F, -1.0F, 1.0F, 0.01F, ValueFormat.SIGNED_PERCENT));
            for (String channel : new String[] {"red", "green", "blue"}) {
                sliders.add(gradeSlider(time, channel + "_strength", 1.0F, 0.0F, 2.0F, 0.01F, ValueFormat.PERCENT));
            }
            for (String channel : new String[] {"red", "green", "blue"}) {
                sliders.add(gradeSlider(time, channel + "_hue", 0.0F, -60.0F, 60.0F, 1.0F, ValueFormat.DEGREES));
            }
            FloatOption[] s = sliders.toArray(FloatOption[]::new);
            grades.put(time, new ColourGrade(time, s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7], s[8], s[9],
                    s[10], s[11], s[12], s[13], s[14], s[15]));
        }
        return Collections.unmodifiableMap(grades);
    }

    /**
     * The sliders of every time of day share labels. Only the set being edited is shown: the
     * all-day set in "all day" mode, the chosen time of day in "by time of day" mode. neutral is
     * the value that leaves the picture alone; the slider starts at {@link #gradeDefault}.
     */
    private static FloatOption gradeSlider(GradeTime time, String name, float neutral, float min, float max,
                                           float step, ValueFormat format) {
        String timeName = EnumOption.storedName(time);
        String labelKey = "lightwork.option.colour_grade." + name;
        return FloatOption.builder("colour_grade." + timeName + "." + name, gradeDefault(time, name, neutral), min, max, step)
                .at(Pages.COLOUR_GRADING, "grade").feature("colour_grading").format(format)
                .text(labelKey, labelKey + ".description")
                .enabledWhen(values -> values.get(LightworkOptions.GRADE_SCHEDULE) != GradeSchedule.OFF)
                .shownWhen(() -> shownGradeTime() == time)
                .register();
    }

    /**
     * The default grade: a light orange-and-blue look at dawn and dusk (warmer golds, a little more
     * colour in dull tones and richer blues in the sky and shade), midday nearly untouched and a cool
     * night that leaves torches and lava warm. The all-day set starts neutral. Every slider can
     * still be set back to neutral by hand; docs/DECISIONS.md (batch) has the reasoning.
     */
    private static float gradeDefault(GradeTime time, String name, float neutral) {
        return switch (time) {
            case DAWN -> switch (name) {
                case "saturation" -> 0.07F;
                case "vibrance" -> 0.16F;
                case "temperature" -> 0.10F;
                case "blue_strength" -> 1.05F;
                default -> neutral;
            };
            case MIDDAY -> name.equals("vibrance") ? 0.05F : neutral;
            case DUSK -> switch (name) {
                case "saturation" -> 0.08F;
                case "vibrance" -> 0.18F;
                case "temperature" -> 0.14F;
                case "blue_strength" -> 1.05F;
                default -> neutral;
            };
            case NIGHT -> switch (name) {
                case "vibrance" -> 0.06F;
                case "temperature" -> -0.06F;
                default -> neutral;
            };
            case ALL_DAY -> neutral;
        };
    }

    /** The set of sliders the page shows right now. */
    public static GradeTime shownGradeTime() {
        GradeSchedule schedule = GRADE_SCHEDULE.get();
        return schedule == GradeSchedule.BY_TIME_OF_DAY ? editedGradeTime : GradeTime.ALL_DAY;
    }

    // Helpers

    private static BoolOption ambient(String name) {
        return BoolOption.builder("particles." + name, true)
                .at(Pages.PARTICLES, "ambient").cost(Cost.LOW).feature("ambient_particles")
                .enabledWhen(LightworkOptions::particlesOn).register();
    }

    private static EnumOption<DustAmount> dust(String name, DustAmount fallback) {
        return EnumOption.builder("particles." + name, DustAmount.class, fallback)
                .at(Pages.PARTICLES, "ambient/dust").cost(Cost.LOW).choiceCost(DustAmount.OFF, Cost.FREE)
                .feature("ambient_particles").enabledWhen(LightworkOptions::particlesOn).register();
    }

    /** A slider of the Layered clouds' own, on the Sky page's clouds while Layered is chosen. */
    private static FloatOption layeredCloudsRow(FloatOption.Builder builder) {
        return builder.at(Pages.SKY, "clouds").feature("layered_clouds").lockedTag("lightwork.tag.layered_clouds_only")
                .enabledWhen(values -> values.get(LightworkOptions.CLOUDS) == Clouds.LAYERED).register();
    }

    private static BoolOption end(String name, Cost cost) {
        return BoolOption.builder("dimensions.end." + name, true)
                .at(Pages.DIMENSIONS, "end").cost(cost).feature("end_" + name).register();
    }

    private static FloatOption glintSlider(String id, Option.Condition enabled) {
        return FloatOption.builder(id, 0.5F, 0.0F, 1.0F, 0.01F)
                .at(Pages.LIGHTING, "glint").feature("glint").enabledWhen(enabled).register();
    }

    /** Whether the water's glint sliders do anything: glint on water, or under it. */
    public static boolean waterGlint(OptionValues values) {
        return values.on(GLINT_WATER) || values.on(SUBMERGED_GLINT);
    }

    /** Whether the ground's glint sliders do anything: glint on any of the other materials. */
    public static boolean groundGlint(OptionValues values) {
        return values.on(GLINT_ICE_SNOW) || values.on(GLINT_METAL_GLASS) || values.on(GLINT_SAND_STONE) || values.on(GLINT_ORES);
    }

    /**
     * Each storm type's rows, under a sub-heading of its own in the section for the fog of storms. They share
     * their labels ("Fog density", and "Mist" or "Sandstorm dust"); the sub-heading names the storm.
     * Rain, thunderstorms, snow and blizzards bring the mist in rain and snow, so their Mist rows need
     * Mist in rain and snow; sandstorms' rows need Sandstorms. Until 1.3.7 the second row was "Cloud
     * particles", for the mist's and the dust's puffs; it keeps that row's saved name and values. The
     * Mist field draws no particles, so neither row needs particles on.
     */
    private static Map<StormType, StormRows> registerStorms() {
        Map<StormType, StormRows> storms = new EnumMap<>(StormType.class);
        for (StormType type : StormType.values()) {
            String name = EnumOption.storedName(type);
            String id = "weather.storms." + name;
            String section = "storm_fog/" + name;
            boolean sandy = type == StormType.SANDSTORM || type == StormType.HABOOB;
            Option.Condition stormShows = sandy ? values -> values.on(SANDSTORMS) : values -> true;
            // Rain, snow and sandstorms start with light fog, their thunder variants with the usual
            // fog (user, 2026-11-16).
            boolean thundery = type == StormType.THUNDERSTORM || type == StormType.BLIZZARD || type == StormType.HABOOB;

            EnumOption<StormFog> fog = EnumOption.builder(id + ".fog", StormFog.class, thundery ? StormFog.NORMAL : StormFog.LIGHT)
                    .at(Pages.WEATHER, section).text("lightwork.option.weather.storm_fog", "lightwork.option." + id + ".fog.description")
                    .enabledWhen(stormShows).register();
            String cloudsLabel = sandy ? "lightwork.option.weather.storm_dust" : "lightwork.option.weather.storm_mist";
            EnumOption.Builder<StormClouds> clouds = EnumOption.builder(id + ".clouds", StormClouds.class, StormClouds.FOLLOW_DENSITY)
                    .at(Pages.WEATHER, section).text(cloudsLabel, "lightwork.option." + id + ".clouds.description")
                    .cost(Cost.LOW).choiceCost(StormClouds.OFF, Cost.FREE)
                    .enabledWhen(stormShows);
            if (!sandy) {
                clouds.needs(RAIN_MIST);
            }
            storms.put(type, new StormRows(fog, clouds.register()));
        }
        return Collections.unmodifiableMap(storms);
    }

    private static EnumOption<SpawnDistance> distance(String id, String page, String section) {
        return EnumOption.builder(id, SpawnDistance.class, SpawnDistance.NEAR)
                .at(page, section).cost(Cost.FREE).choiceCost(SpawnDistance.MEDIUM, Cost.LOW)
                .choiceCost(SpawnDistance.FAR, Cost.MEDIUM).choiceCost(SpawnDistance.VERY_FAR, Cost.MEDIUM)
                .enabledWhen(LightworkOptions::particlesOn).register();
    }

    /** Only matters past Near, where Fill draws more and costs more. */
    private static EnumOption<DistanceFill> distanceFill(String id, String page, String section, EnumOption<SpawnDistance> distance) {
        return EnumOption.builder(id, DistanceFill.class, DistanceFill.SPREAD)
                .at(page, section).cost(Cost.FREE).choiceCost(DistanceFill.FILL, Cost.HIGH)
                .enabledWhen(values -> particlesOn(values) && values.get(distance) != SpawnDistance.NEAR).register();
    }

    /** Sunbeams in the air are made from a sun map, so they need one; those under water don't. */
    private static boolean anySunbeams(OptionValues values) {
        return values.on(SUNBEAMS) && LightingPlan.anySun(values) || values.on(UNDERWATER_SUNBEAMS);
    }

    private static boolean lampShaftsPossible(OptionValues values) {
        return values.get(LIGHTING_MODE) == LightingMode.RAY_TRACED;
    }

    private static boolean anyMirrors(OptionValues values) {
        return values.on(WATER_MIRRORS) || values.on(ICE_MIRRORS);
    }

    /** Foam motion moves the edge foam and the foam where falling water lands, so it matters while either is on. */
    private static boolean anyFoam(OptionValues values) {
        return values.on(EDGE_FOAM) || values.on(ENHANCED_WATER);
    }

    private static boolean particlesOn(OptionValues values) {
        return values.get(PARTICLE_DENSITY) != ParticleDensity.OFF;
    }

    /**
     * Whether the Mist field has anything to draw, so its distance and layers matter: any of the rows
     * that bring it mist, dust or haze. The particles amount plays no part since 1.3.7.
     */
    private static boolean anyMist(OptionValues values) {
        return values.on(RAIN_MIST) || values.on(SAND_DRIFTS) || values.on(SANDSTORMS) || values.on(NETHER_ASH_HAZE)
            || values.on(END_MIST);
    }
}
