package com.thenathe.lightwork.render;

import com.thenathe.lightwork.api.ShadowMethod;
import java.util.Arrays;

/**
 * Every setting the renderer reads, as one immutable snapshot. The defaults are the ones in
 * docs/PLAN.md section 5.
 *
 * <p>The renderer never reads the config system directly: the settings stream publishes a new
 * snapshot through {@link RenderSettingsAccess#publish} whenever the user changes something, and
 * render code calls {@link RenderSettingsAccess#current()} once per frame. Percent sliders are
 * stored as fractions (100% is {@code 1.0f}).
 */
public record RenderSettings(
    General general,
    PixelLock pixelLock,
    Sky sky,
    Fog fog,
    Lighting lighting,
    ColorGrading colorGrading,
    Shadows shadows,
    Water water,
    Vegetation vegetation,
    Particles particles,
    Weather weather,
    Outlines outlines,
    Shapes shapes,
    Dimensions dimensions,
    long previewDayTime
) {
    /** No time-of-day preview: draw with the world's own time. */
    public static final long NO_PREVIEW = -1L;

    public static final RenderSettings DEFAULTS = new RenderSettings(
        General.DEFAULTS,
        PixelLock.DEFAULTS,
        Sky.DEFAULTS,
        Fog.DEFAULTS,
        Lighting.DEFAULTS,
        ColorGrading.DEFAULTS,
        Shadows.DEFAULTS,
        Water.DEFAULTS,
        Vegetation.DEFAULTS,
        Particles.DEFAULTS,
        Weather.DEFAULTS,
        Outlines.DEFAULTS,
        Shapes.DEFAULTS,
        Dimensions.DEFAULTS,
        NO_PREVIEW
    );

    public boolean hasPreview() {
        return previewDayTime != NO_PREVIEW;
    }

    public enum AntiAliasing { OFF, FXAA, TAA }

    /** How the world is brought up from its render size (render.feature.upscale.WorldScale). */
    public enum Upscaling { OFF, BILINEAR, FSR1, FSR3 }

    /**
     * {@code renderScale} is a percentage of the window's size per side, 50 to 100; {@code sharpness}
     * is RCAS's, 0 (no sharpening pass) to 1.
     */
    public record General(AntiAliasing antiAliasing, boolean moddedBiomeFogColors, Upscaling upscaling, int renderScale,
                          float sharpness) {
        public static final General DEFAULTS = new General(AntiAliasing.OFF, true, Upscaling.OFF, 67, 0.5f);

        /** FSR 3 does the anti-aliasing while it is chosen: FXAA and TAA stand aside. */
        public boolean fsr3() {
            return upscaling == Upscaling.FSR3;
        }
    }

    /**
     * Whether shadows and the light sunbeams leave on surfaces are locked to the texels of what they
     * land on. Every other effect on a surface always is (include/pixel_lock.glsl).
     */
    /** Shadows are always locked to texels, so only the light that sunbeams leave has a say. */
    public record PixelLock(boolean sunbeams) {
        public static final PixelLock DEFAULTS = new PixelLock(true);
    }

    public enum SkyPalette { VANILLA_COLOURS, COMPUTED }

    public enum CloudStyle { OFF, FLAT, FANCY, LAYERED }

    /**
     * @param cloudReach   how far the Layered clouds reach, in blocks
     * @param cloudShadows whether the Layered clouds cast shadows on the land (their shading of
     *                     themselves stays either way)
     */
    public record Sky(SkyPalette palette, boolean fallingStars, CloudStyle clouds, int cloudLayers, int cloudReach, boolean cloudShadows) {
        public static final Sky DEFAULTS = new Sky(SkyPalette.VANILLA_COLOURS, true, CloudStyle.FANCY, 1, 8192, true);
    }

    public enum FogLook { VANILLA, HAZE, OFF }

    /** Mist wisp detail: the wisps for every pixel, or at the terrain's vertices. */
    public enum MistWisps { PER_PIXEL, PER_VERTEX }

    /**
     * biomeHazeTint: how much of each biome's haze colour shows (0 the plain temperate haze, 1 the
     * biome's own). sunGlow: the warm glow toward a low sun and the haze's twilight warming (1 as built).
     */
    public record Fog(FogLook look, float density, boolean mistBanks, MistWisps mistWisps, float biomeHazeTint, float sunGlow) {
        public static final Fog DEFAULTS = new Fog(FogLook.HAZE, 1.0f, true, MistWisps.PER_PIXEL, 1.0f, 1.0f);
    }

    public record Lighting(
        boolean halo,
        float haloStrength,
        boolean glowHeat,
        boolean sunbeams,
        float sunbeamStrength,
        boolean underwaterSunbeams,
        float underwaterSunbeamStrength,
        SunbeamQuality sunbeamQuality,
        boolean glintWater,
        WaterSparkle waterSparkle,
        boolean glintIceSnow,
        boolean glintMetalGlass,
        boolean glintSandStone,
        boolean submergedGlint,
        float glintWaterSoftness,
        float glintWaterIntensity,
        float glintGroundSoftness,
        float glintGroundIntensity,
        boolean nightColorTone,
        boolean glintOres,
        boolean heatShimmer,
        OreSparkle oreSparkle,
        boolean sunbeamQuickEdges,
        boolean sunbeamQuickShadows,
        boolean lampShafts,
        boolean sunbeamLanding,
        int sunbeamFrames
    ) {
        public static final Lighting DEFAULTS = new Lighting(
            true, 1.0f, true, true, 2.0f, true, 1.5f, SunbeamQuality.LOW, true, WaterSparkle.GENTLE, true, true, false, true,
            0.5f, 0.5f, 0.5f, 0.5f, true, true, true, OreSparkle.GENTLE, false, false, true, true, 2);

        /** Whether anything glints above water. */
        public boolean landGlint() {
            return glintWater || glintIceSnow || glintMetalGlass || glintSandStone || glintOres;
        }
    }

    public enum WaterSparkle { STILL, GENTLE, LIVELY }

    public enum OreSparkle { STILL, GENTLE }

    /**
     * How finely sunbeams are drawn: the divisor of the screen size their texture uses, and whether each line of
     * sight has many more slices. Where rays can't be sent, Ray traced is drawn as Ultra.
     */
    public enum SunbeamQuality {
        LOW(4, false),
        MEDIUM(2, false),
        HIGH(1, false),
        ULTRA(1, true),
        RAY_TRACED(1, true);

        private final int divisor;
        private final boolean isFine;

        SunbeamQuality(int divisor, boolean isFine) {
            this.divisor = divisor;
            this.isFine = isFine;
        }

        public int divisor() {
            return divisor;
        }

        /** Whether there are so many slices that hardly any smoothing is needed. */
        public boolean isFine() {
            return isFine;
        }
    }

    public enum GradeSchedule { OFF, ALL_DAY, BY_TIME_OF_DAY }

    /**
     * One colour grade, in the settings' units: exposure in stops, hues in degrees, channel strengths
     * around 1, everything else a fraction around 0. Neutral values leave the image unchanged.
     */
    public record Grade(
        float exposure,
        float contrast,
        float shadows,
        float midtones,
        float highlights,
        float saturation,
        float vibrance,
        float hueShift,
        float temperature,
        float tint,
        float redStrength,
        float greenStrength,
        float blueStrength,
        float redHue,
        float greenHue,
        float blueHue
    ) {
        public static final Grade NEUTRAL = new Grade(
            0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f);
    }

    /** The curves the tonemap offers; VANILLA_FRIENDLY only rolls off what the grade pushes past white. */
    public enum ToneCurve { VANILLA_FRIENDLY, ACES, AGX, HABLE }

    public record ColorGrading(GradeSchedule schedule, Grade allDay, Grade dawn, Grade midday, Grade dusk, Grade night,
                               ToneCurve toneCurve) {
        public static final ColorGrading DEFAULTS = new ColorGrading(
            GradeSchedule.OFF, Grade.NEUTRAL, Grade.NEUTRAL, Grade.NEUTRAL, Grade.NEUTRAL, Grade.NEUTRAL);

        public ColorGrading(GradeSchedule schedule, Grade allDay, Grade dawn, Grade midday, Grade dusk, Grade night) {
            this(schedule, allDay, dawn, midday, dusk, night, ToneCurve.VANILLA_FRIENDLY);
        }
    }

    public enum LightModel { SHADOWS_ONLY, RELIT }

    /**
     * {@code reach} is where the shadows of the sun and moon have faded out, and {@code landReach} how far there is land to
     * cast them, which can be less. {@code mobReach} is how far from the camera mobs cast shadows, in blocks.
     * {@code method} says whether hardware rays have a part near the camera; grid rays answer for everything else.
     */
    public record Shadows(
        boolean enabled,
        LightModel lightModel,
        float darkness,
        float sunBrightness,
        float sunlightColour,
        int reach,
        int landReach,
        boolean entityShadows,
        boolean entityShadowsByLamps,
        int mobReach,
        boolean inWater,
        FarShadows farShadows,
        ShadowMethod method
    ) {
        public static final Shadows DEFAULTS = new Shadows(
            true, LightModel.RELIT, 1.0f, 0.0f, 1.0f, 256, 256, true, true, 128, true, FarShadows.SCREEN_SPACE, ShadowMethod.CACHED_MAP);
    }

    /** Shadows past the shadow distance: none, from the depth buffer, or also from the land's heightfield. */
    public enum FarShadows { OFF, SCREEN_SPACE, ADVANCED }

    public enum WaterPalette { VANILLA_COLOURS, ENHANCED, NATURAL }

    public enum JumpSplash { OFF, BASIC, ADVANCED }

    /** Foam on flowing water stays put, or travels downstream with the current. */
    public enum FoamMotion { STATIONARY, DRIFTING }

    /** The swash's sheet: clear water, foam up and back, or foam up and clear water back. */
    public enum ShoreFilm { WATER, FOAM, FOAM_IN_WATER_OUT }

    public enum ReflectionKind { CURRENT, SCREEN_SPACE, RAY_TRACED }

    /** Reflection detail: the most screen steps a reflected ray takes (lightwork_screen_trace), which usually needs far fewer. Simple traces nothing. */
    public enum MirrorDetail {
        COARSE(40),
        BALANCED(72),
        FINE(128);

        private final int screenSteps;

        MirrorDetail(int screenSteps) {
            this.screenSteps = screenSteps;
        }

        public int screenSteps() {
            return screenSteps;
        }
    }

    public record Water(
        WaterPalette palette,
        ReflectionKind reflectionKind,
        boolean mirrors,
        boolean iceMirrors,
        boolean smoothMirrors,
        int reflectionReach,
        MirrorDetail mirrorDetail,
        float mirrorStrength,
        boolean biomeAndDepthColor,
        boolean edgeFoam,
        boolean edgeFoamBlocksOnly,
        int foamMinBlocks,
        FoamMotion foamMotion,
        boolean lavaCrust,
        boolean lavaCrustUnderground,
        boolean netherLavaCrust,
        boolean floatingLeaves,
        boolean caustics,
        boolean underwaterDepthBlur,
        boolean largeWaterTextures,
        int largeTextureScale,
        JumpSplash jumpSplash,
        boolean oceanWaves,
        float shoreRunUp,
        ShoreFilm shoreFilm,
        float waveFoam,
        boolean wakes,
        float wakeStrength,
        boolean wakeFoam
    ) {
        public static final Water DEFAULTS = new Water(
            WaterPalette.VANILLA_COLOURS, ReflectionKind.CURRENT, true, true, true, 64, MirrorDetail.BALANCED, 1.0f, true, true, true, 1, FoamMotion.STATIONARY, true,
            true, true, true, true, false,
            true, 4, JumpSplash.ADVANCED, false, 1.0f, ShoreFilm.WATER, 1.0f, true, 1.0f, true);
    }

    public record Vegetation(boolean swayingGrass, boolean swayingPlants, boolean swayingLeaves, boolean swayingLanterns,
                             boolean groundLeaves) {
        public static final Vegetation DEFAULTS = new Vegetation(false, false, false, true, true);
    }

    public enum ParticleDensity { FULL, SPARSE, OFF }


    /** How many dust specks float in the air, as a share of the amount before 1.2.4 (Dusty). */
    public enum DustAmount {
        OFF(0.0f),
        SPOTLESS(0.1f),
        CLEAN(0.25f),
        TIDY(0.5f),
        DUSTY(1.0f),
        FILTHY(2.0f);

        public final float share;

        DustAmount(float share) {
            this.share = share;
        }
    }

    public record Particles(
        ParticleDensity density,
        boolean fireflySwarms,
        DustAmount dustAboveGround,
        DustAmount dustBelowGround,
        boolean pollen,
        boolean spores,
        boolean enhancedFire,
        boolean emberVeins,
        boolean burnMarks,
        boolean enhancedWater,
        SpawnDistance distance,
        DistanceFill distanceFill,
        boolean fallingLeaves
    ) {
        public static final Particles DEFAULTS = new Particles(
            ParticleDensity.FULL, true, DustAmount.CLEAN, DustAmount.DUSTY, true, true, true, true, true,
            true, SpawnDistance.NEAR, DistanceFill.SPREAD, true);

        /** Whether any dust specks are drawn anywhere. */
        public boolean dustSpecks() {
            return dustAboveGround != DustAmount.OFF || dustBelowGround != DustAmount.OFF;
        }
    }

    /**
     * How far around the camera particles spawn and are drawn, as a multiple of the classic (Near)
     * distance. The weather and the ambient particles each have their own.
     */
    public enum SpawnDistance {
        NEAR(1.0f),
        MEDIUM(1.4f),
        FAR(1.8f),
        VERY_FAR(2.4f);

        public final float radius;

        SpawnDistance(float radius) {
            this.radius = radius;
        }
    }

    /**
     * Beyond Near: Spread keeps the number of particles and spreads them over the larger area;
     * Fill keeps Near's density, so the count (and the cap) grows with the area.
     */
    public enum DistanceFill { SPREAD, FILL }

    public enum PrecipitationLook { VANILLA, VANILLA_PLUS, LIGHTWORK }

    /**
     * How thick Lightwork's own weather is. Single particles (drops, flakes, grains, grit) are
     * multiplied by {@code particles}; what makes the air thick (snow and sand fog, mist and dust
     * clouds) only by {@code thickness}, so Dense is a heavy storm rather than a white-out.
     */
    public enum WeatherDensity {
        LIGHT(1.0f, 1.0f, 1),
        MEDIUM(2.0f, 1.08f, 1),
        HEAVY(3.0f, 1.15f, 2),
        DENSE(4.5f, 1.22f, 4);

        public final float particles;
        public final float thickness;
        /** How many rain drops or snowflakes share a quad further from the camera, with Group distant drops and flakes on. */
        public final int dropsPerQuad;

        WeatherDensity(float particles, float thickness, int dropsPerQuad) {
            this.particles = particles;
            this.thickness = thickness;
            this.dropsPerQuad = dropsPerQuad;
        }
    }

    public record Weather(
        PrecipitationLook precipitation,
        WeatherDensity density,
        boolean rainMist,
        boolean driftingSand,
        boolean sandDrifts,
        boolean sandstorms,
        boolean stormAtmosphere,
        boolean polarLights,
        boolean meteorNights,
        boolean farFireworks,
        SpawnDistance distance,
        DistanceFill distanceFill,
        boolean rainDrips,
        boolean wallStreaks,
        Glass glass,
        Storms storms,
        boolean puddles,
        boolean rainbows,
        boolean snowyLeaves,
        VisualSnow visualSnow,
        boolean groupedDrops
    ) {
        public static final Weather DEFAULTS = new Weather(PrecipitationLook.LIGHTWORK, WeatherDensity.MEDIUM, true, true, true, true, true,
            true, true, true, SpawnDistance.NEAR, DistanceFill.SPREAD, true, true, Glass.DEFAULTS, Storms.DEFAULTS, true, true, true,
            VisualSnow.DEFAULTS, true);
    }

    public enum SnowyLeavesLook { WHOLE, TOPS }

    /**
     * Visual snowlogging (the snow round): snow Lightwork draws on the land without placing a block.
     * Each item's switch already has the master folded in, so a row reads false while the master is
     * off; {@link #on} is the master itself. The leaves' look is the exception: it is Snowy leaves'
     * own choice since visual-snow-120, which never needed the master.
     */
    public record VisualSnow(
        boolean on,
        boolean blocks,
        boolean drips,
        boolean underTrees,
        boolean underOverhangs,
        SnowyLeavesLook leaves,
        boolean grass,
        boolean moreFlakes
    ) {
        public static final VisualSnow DEFAULTS = new VisualSnow(false, false, false, false, false, SnowyLeavesLook.WHOLE,
            false, false);

        /** The master and the rows as saved: every row but the leaves' look counts only while the master is on. */
        public static VisualSnow of(boolean on, boolean blocks, boolean drips, boolean underTrees, boolean underOverhangs,
                                    SnowyLeavesLook leaves, boolean grass, boolean moreFlakes) {
            return new VisualSnow(on, on && blocks, on && drips, on && underTrees, on && underOverhangs,
                leaves, on && grass, on && moreFlakes);
        }
    }

    /**
     * How thick a storm's fog gets, as a multiple of the fog it had before these settings: Normal
     * is exactly 1, so the default draws what it always did.
     */
    public enum StormFog {
        LIGHT(0.5f),
        NORMAL(1.0f),
        DENSE(2.0f),
        VERY_DENSE(3.5f);

        public final float thickness;

        StormFog(float thickness) {
            this.thickness = thickness;
        }
    }

    /**
     * Lightning in every storm with thunder: flashes inside Lightwork's clouds (and the light they
     * throw on the air and the land), and vanilla's bolts drawn as branching strikes.
     */
    public record Lightning(boolean inClouds, boolean branching) {
        public static final Lightning DEFAULTS = new Lightning(true, true);
    }

    /** One storm type's look: its fog, and whether it brings its mist or dust (the Mist or Sandstorm dust row). */
    public record Storm(StormFog fog, boolean clouds) {
        public static final Storm DEFAULT = new Storm(StormFog.NORMAL, true);

        float cloudShare() {
            return clouds ? 1.0f : 0.0f;
        }
    }

    /**
     * Each storm type's look. The storm model knows rain, snow and sand, and thunder over each of
     * them; a storm partway between (thunder rolling in) blends the two types' values by the
     * thunder level. When both types agree the value is exact, so the defaults change nothing.
     */
    public record Storms(Lightning lightning, Storm rain, Storm thunderstorm, Storm snow, Storm blizzard, Storm sandstorm, Storm haboob) {
        public static final Storms DEFAULTS = new Storms(Storm.DEFAULT, Storm.DEFAULT, Storm.DEFAULT, Storm.DEFAULT, Storm.DEFAULT,
            Storm.DEFAULT);

        /** The storm types' looks with the default lightning. */
        public Storms(Storm rain, Storm thunderstorm, Storm snow, Storm blizzard, Storm sandstorm, Storm haboob) {
            this(Lightning.DEFAULTS, rain, thunderstorm, snow, blizzard, sandstorm, haboob);
        }

        public float rainFog(float thunder) {
            return BlendMath.lerp(rain.fog.thickness, thunderstorm.fog.thickness, thunder);
        }

        public float snowFog(float thunder) {
            return BlendMath.lerp(snow.fog.thickness, blizzard.fog.thickness, thunder);
        }

        public float sandFog(float thunder) {
            return BlendMath.lerp(sandstorm.fog.thickness, haboob.fog.thickness, thunder);
        }

        /** The share of the rain's mist kept: 1 with the storms' Mist rows on, 0 off. */
        public float rainClouds(float thunder) {
            return BlendMath.lerp(rain.cloudShare(), thunderstorm.cloudShare(), thunder);
        }

        public float snowClouds(float thunder) {
            return BlendMath.lerp(snow.cloudShare(), blizzard.cloudShare(), thunder);
        }

        public float sandClouds(float thunder) {
            return BlendMath.lerp(sandstorm.cloudShare(), haboob.cloudShare(), thunder);
        }
    }

    /** Weather on glass: frost and snow, and dust after sandstorms, which only a JVM property tells apart. */
    public record Glass(boolean enabled, boolean frost, boolean dust) {
        public static final Glass DEFAULTS = new Glass(true, true, true);
    }

    public enum GlowColour { ENCHANT, BLUE, CYAN, GREEN, GOLD, RED, WHITE }

    /**
     * diffusion: 0 a crisp line, 0.5 the original soft glow, 1 twice as soft. wornArmour: also enchanted armour that is worn.
     * hideShimmer: no vanilla glint on what gets an outline. trimColours: trimmed armour glows in its trim's colour.
     * inMenus: also enchanted items in the hotbar and on screens. menuSize: how wide the glow is there, of its usual width.
     */
    public record Outlines(boolean enchantmentOutlines, GlowColour colour, float intensity, int size, float saturation,
                           float diffusion, boolean wornArmour, boolean hideShimmer, boolean trimColours, boolean inMenus, float menuSize) {
        public static final Outlines DEFAULTS = new Outlines(true, GlowColour.ENCHANT, 1.0f, 10, 0.8f, 0.5f, true, false, true, true, 1.0f);
    }

    /**
     * What has thickness that is flat otherwise (render.feature.shapes). layerThickness: how far worn layers stand out past
     * where the game draws them, in the pixels of their model. distance: how far away they still do, in blocks.
     * blockThickness: a share of what each kind of block has by itself (render.feature.shapes.FlatBlock). extras: small things that
     * the game has nothing of.
     */
    public record Shapes(
        boolean wornArmour, boolean animalGear, boolean clothing, boolean playerSkins, float layerThickness, int distance, boolean mace,
        boolean ladders, boolean rails, boolean sugarCane, boolean otherBlocks, float blockThickness,
        Extras extras
    ) {
        public static final Shapes DEFAULTS =
            new Shapes(false, false, false, false, 0.5f, 32, false, false, false, false, false, 1.0f, Extras.DEFAULTS);
    }

    /** Something that is here and there. share: how many of the places where it could be have it, from 0 to 1. */
    public record Scattered(boolean isOn, float share) {
        public static final Scattered NONE = new Scattered(false, 0.0f);
    }

    /** What grows out of blocks or lies on them (render.feature.shapes.Growth). threads: of moss and roots. */
    public record Extras(
        Scattered cactusArms, Scattered branches, Scattered roots, Scattered knots, Scattered fungi, Scattered twigs,
        Scattered pebbles, Scattered threads, Scattered cobwebs, Scattered icicles, Scattered seaLife
    ) {
        public static final Extras DEFAULTS = new Extras(Scattered.NONE, Scattered.NONE, Scattered.NONE, Scattered.NONE, Scattered.NONE,
            Scattered.NONE, Scattered.NONE, Scattered.NONE, Scattered.NONE, Scattered.NONE, Scattered.NONE);

        /** Asked for every block of every chunk mesh. */
        public boolean isAnyOn() {
            return cactusArms.isOn || branches.isOn || roots.isOn || knots.isOn || fungi.isOn || twigs.isOn
                || pebbles.isOn || threads.isOn || cobwebs.isOn || icicles.isOn || seaLife.isOn;
        }
    }

    /**
     * The Nether's and the End's switches. Per-dimension switches for modded dimensions live with the
     * config system and are applied by {@code render.frame.DimensionGate}.
     */
    public record Dimensions(
        boolean netherAshHaze,
        boolean endHaze,
        boolean endSkyGlow,
        boolean endColorTint,
        boolean endMotes,
        boolean endMist
    ) {
        public static final Dimensions DEFAULTS = new Dimensions(true, true, true, true, true, true);
    }
}
