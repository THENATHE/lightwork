package com.thenathe.litelights.render;

import com.thenathe.litelights.config.AlwaysOn;
import com.thenathe.litelights.config.BoolOption;
import com.thenathe.litelights.config.FloatOption;
import com.thenathe.litelights.config.LiteLightsConfig;
import com.thenathe.litelights.config.LiteLightsOptions.ColourGrade;
import com.thenathe.litelights.config.LiteLightsOptions.GradeTime;
import com.thenathe.litelights.config.LightingPlan;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.MatchingMods;
import com.thenathe.litelights.config.OptionValues;
import com.thenathe.litelights.config.PreviewTime;
import com.thenathe.litelights.config.ShadowReach;

/**
 * Turns the config system's options into {@link RenderSettings} snapshots. Once per frame,
 * {@link #refresh()} compares the registry's change counter and the time-of-day preview with what
 * the current snapshot was built from, and publishes a new snapshot only when either moved, so
 * render code never reads options directly and never takes a lock.
 */
public final class RenderSettingsFeed {
    private static long builtFromChangeCount = Long.MIN_VALUE;
    private static PreviewTime.Time builtFromPreview;

    private RenderSettingsFeed() {
    }

    public static void refresh() {
        long changeCount = LiteLightsConfig.registry().changeCount();
        PreviewTime.Time preview = PreviewTime.current();
        if (changeCount == builtFromChangeCount && preview == builtFromPreview) {
            return;
        }
        builtFromChangeCount = changeCount;
        builtFromPreview = preview;
        RenderSettingsAccess.publish(build());
    }

    /** QA only: after a change that isn't one of an option ({@link AlwaysOn#setForQa}). */
    public static void rebuildForQa() {
        builtFromChangeCount = Long.MIN_VALUE;
    }

    static RenderSettings build() {
        return new RenderSettings(
            new RenderSettings.General(
                RenderSettings.AntiAliasing.valueOf(LiteLightsOptions.ANTI_ALIASING.get().name()),
                LiteLightsOptions.WORLD_COLOURS.on() && AlwaysOn.MODDED_BIOME_FOG.isOn(),
                RenderSettings.Upscaling.valueOf(LiteLightsOptions.UPSCALING.get().name()),
                LiteLightsOptions.RENDER_SCALE.value(),
                LiteLightsOptions.UPSCALE_SHARPNESS.value()),
            new RenderSettings.PixelLock(LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.on()),
            new RenderSettings.Sky(
                RenderSettings.SkyPalette.valueOf(LiteLightsOptions.SKY_PALETTE.get().name()),
                LiteLightsOptions.FALLING_STARS.on(),
                RenderSettings.CloudStyle.valueOf(LiteLightsOptions.CLOUDS.get().name()),
                LiteLightsOptions.CLOUD_LAYERS.value(),
                LiteLightsOptions.CLOUD_REACH.value(),
                LiteLightsOptions.CLOUD_SHADOWS.on()),
            new RenderSettings.Fog(
                RenderSettings.FogLook.valueOf(LiteLightsOptions.FOG_LOOK.get().name()),
                LiteLightsOptions.FOG_DENSITY.value(),
                LiteLightsOptions.MIST_BANKS.on(),
                RenderSettings.MistWisps.valueOf(LiteLightsOptions.MIST_WISPS.get().name()),
                LiteLightsOptions.BIOME_HAZE_TINT.value(),
                LiteLightsOptions.SUN_GLOW.value()),
            new RenderSettings.Lighting(
                LiteLightsOptions.HALO.on(),
                LiteLightsOptions.HALO_STRENGTH.value(),
                LiteLightsOptions.GLOW_HEAT.on(),
                LiteLightsOptions.SUNBEAMS.on(),
                LiteLightsOptions.SUNBEAM_STRENGTH.value(),
                LiteLightsOptions.UNDERWATER_SUNBEAMS.on(),
                LiteLightsOptions.SUNBEAM_STRENGTH.value() * LiteLightsOptions.UNDERWATER_SUNBEAM_SHARE,
                RenderSettings.SunbeamQuality.valueOf(LiteLightsOptions.SUNBEAM_QUALITY.effective().name()),
                LiteLightsOptions.GLINT_WATER.on(),
                RenderSettings.WaterSparkle.valueOf(LiteLightsOptions.WATER_SPARKLE.get().name()),
                LiteLightsOptions.GLINT_ICE_SNOW.on(),
                LiteLightsOptions.GLINT_METAL_GLASS.on(),
                LiteLightsOptions.GLINT_SAND_STONE.on(),
                LiteLightsOptions.SUBMERGED_GLINT.on(),
                LiteLightsOptions.GLINT_WATER_SOFTNESS.value(),
                LiteLightsOptions.GLINT_WATER_INTENSITY.value(),
                LiteLightsOptions.GLINT_GROUND_SOFTNESS.value(),
                LiteLightsOptions.GLINT_GROUND_INTENSITY.value(),
                LiteLightsOptions.NIGHT_TONE.on(),
                LiteLightsOptions.GLINT_ORES.on(),
                LiteLightsOptions.HEAT_SHIMMER.on(),
                RenderSettings.OreSparkle.valueOf(LiteLightsOptions.ORE_SPARKLE.get().name()),
                LiteLightsOptions.SUNBEAM_QUICK_EDGES.on(),
                // Quick sunbeam shadows read one texel of the shadow map instead of four, and there is no map now.
                false,
                LiteLightsOptions.LAMP_SHAFTS.on(),
                LiteLightsOptions.SUNBEAM_LANDING.on(),
                LiteLightsOptions.SUNBEAM_FRAMES.value()),
            new RenderSettings.ColorGrading(
                gradeSchedule(),
                grade(GradeTime.ALL_DAY),
                grade(GradeTime.DAWN),
                grade(GradeTime.MIDDAY),
                grade(GradeTime.DUSK),
                grade(GradeTime.NIGHT),
                RenderSettings.ToneCurve.valueOf(LiteLightsOptions.TONE_CURVE.get().name())),
            new RenderSettings.Shadows(
                LightingPlan.anySun(OptionValues.LIVE),
                RenderSettings.LightModel.valueOf(LiteLightsOptions.LIGHT_MODEL.get().name()),
                LiteLightsOptions.SHADOW_DARKNESS.value(),
                LiteLightsOptions.SUN_BRIGHTNESS.value(),
                LiteLightsOptions.SUNLIGHT_COLOUR.value(),
                ShadowReach.fadedOut(OptionValues.LIVE),
                ShadowReach.ofLand(OptionValues.LIVE),
                LightingPlan.mobsInSun(OptionValues.LIVE),
                LightingPlan.mobsByTorches(OptionValues.LIVE),
                LightingPlan.mobDistance(OptionValues.LIVE),
                LiteLightsOptions.SHADOWS_IN_WATER.on(),
                RenderSettings.FarShadows.valueOf(LiteLightsOptions.FAR_SHADOWS.get().name()),
                LightingPlan.sunMethod(OptionValues.LIVE)),
            new RenderSettings.Water(
                RenderSettings.WaterPalette.valueOf(LiteLightsOptions.WATER_PALETTE.get().name()),
                RenderSettings.ReflectionKind.valueOf(LiteLightsOptions.REFLECTION_KIND.get().name()),
                LiteLightsOptions.WATER_MIRRORS.on(),
                LiteLightsOptions.ICE_MIRRORS.on(),
                LiteLightsOptions.SMOOTH_MIRRORS.on(),
                LiteLightsOptions.REFLECTION_REACH.value(),
                RenderSettings.MirrorDetail.valueOf(LiteLightsOptions.MIRROR_DETAIL.get().name()),
                LiteLightsOptions.MIRROR_STRENGTH.value(),
                LiteLightsOptions.BIOME_DEPTH_COLOUR.on(),
                LiteLightsOptions.EDGE_FOAM.on(),
                LiteLightsOptions.EDGE_FOAM_BLOCKS_ONLY.on(),
                LiteLightsOptions.FOAM_MIN_BLOCKS.value(),
                RenderSettings.FoamMotion.valueOf(LiteLightsOptions.FOAM_MOTION.get().name()),
                LiteLightsOptions.LAVA_CRUST.on(),
                LiteLightsOptions.LAVA_CRUST_UNDERGROUND.on(),
                LiteLightsOptions.NETHER_LAVA_CRUST.on(),
                LiteLightsOptions.FLOATING_LEAVES.on(),
                LiteLightsOptions.CAUSTICS.on(),
                LiteLightsOptions.UNDERWATER_BLUR.on(),
                LiteLightsOptions.LARGE_WATER_TEXTURES.on(),
                LiteLightsOptions.LARGE_TEXTURE_SCALE.value(),
                RenderSettings.JumpSplash.valueOf(LiteLightsOptions.JUMP_SPLASH.get().name()),
                LiteLightsOptions.OCEAN_WAVES.on(),
                LiteLightsOptions.SHORE_RUN_UP.value(),
                RenderSettings.ShoreFilm.valueOf(LiteLightsOptions.SHORE_FILM.get().name()),
                LiteLightsOptions.WAVE_FOAM.value(),
                LiteLightsOptions.WAKES.on(),
                LiteLightsOptions.WAKE_STRENGTH.value(),
                LiteLightsOptions.WAKE_FOAM.on()),
            new RenderSettings.Vegetation(
                LiteLightsOptions.SWAY_GRASS.on(),
                LiteLightsOptions.SWAY_PLANTS.on(),
                LiteLightsOptions.SWAY_LEAVES.on(),
                MatchingMods.isOurs(LiteLightsOptions.SWAY_LANTERNS),
                LiteLightsOptions.GROUND_LEAVES.on()),
            new RenderSettings.Particles(
                RenderSettings.ParticleDensity.valueOf(LiteLightsOptions.PARTICLE_DENSITY.get().name()),
                LiteLightsOptions.FIREFLY_SWARMS.on(),
                RenderSettings.DustAmount.valueOf(LiteLightsOptions.DUST_ABOVE_GROUND.get().name()),
                RenderSettings.DustAmount.valueOf(LiteLightsOptions.DUST_BELOW_GROUND.get().name()),
                LiteLightsOptions.POLLEN.on(),
                LiteLightsOptions.SPORES.on(),
                LiteLightsOptions.ENHANCED_FIRE.on(),
                LiteLightsOptions.ENHANCED_FIRE.on() && LiteLightsOptions.EMBER_VEINS.on(),
                LiteLightsOptions.ENHANCED_FIRE.on() && LiteLightsOptions.BURN_MARKS.on(),
                LiteLightsOptions.ENHANCED_WATER.on(),
                RenderSettings.SpawnDistance.valueOf(LiteLightsOptions.PARTICLE_DISTANCE.get().name()),
                RenderSettings.DistanceFill.valueOf(LiteLightsOptions.PARTICLE_DISTANCE_FILL.get().name()),
                LiteLightsOptions.FALLING_LEAVES.on()),
            new RenderSettings.Weather(
                RenderSettings.PrecipitationLook.valueOf(LiteLightsOptions.PRECIPITATION.get().name()),
                RenderSettings.WeatherDensity.valueOf(LiteLightsOptions.WEATHER_DENSITY.get().name()),
                LiteLightsOptions.RAIN_MIST.on(),
                LiteLightsOptions.DRIFTING_SAND.on(),
                LiteLightsOptions.SAND_DRIFTS.on(),
                LiteLightsOptions.SANDSTORMS.on(),
                LiteLightsOptions.STORM_ATMOSPHERE.on(),
                LiteLightsOptions.POLAR_LIGHTS.on(),
                LiteLightsOptions.METEOR_NIGHTS.on(),
                LiteLightsOptions.FAR_FIREWORKS.on(),
                RenderSettings.SpawnDistance.valueOf(LiteLightsOptions.WEATHER_DISTANCE.get().name()),
                RenderSettings.DistanceFill.valueOf(LiteLightsOptions.WEATHER_DISTANCE_FILL.get().name()),
                LiteLightsOptions.RAIN_DRIPS.on(),
                LiteLightsOptions.WALL_STREAKS.on(),
                new RenderSettings.Glass(
                    LiteLightsOptions.GLASS_WEATHER.on(),
                    AlwaysOn.GLASS_FROST.isOn(),
                    AlwaysOn.GLASS_DUST.isOn()),
                new RenderSettings.Storms(
                    new RenderSettings.Lightning(MatchingMods.isOurs(LiteLightsOptions.CLOUD_LIGHTNING), MatchingMods.isOurs(LiteLightsOptions.BRANCHING_LIGHTNING)),
                    storm(LiteLightsOptions.StormType.RAIN),
                    storm(LiteLightsOptions.StormType.THUNDERSTORM),
                    storm(LiteLightsOptions.StormType.SNOW),
                    storm(LiteLightsOptions.StormType.BLIZZARD),
                    storm(LiteLightsOptions.StormType.SANDSTORM),
                    storm(LiteLightsOptions.StormType.HABOOB)),
                LiteLightsOptions.PUDDLES.on(),
                LiteLightsOptions.RAINBOWS.on(),
                MatchingMods.snowyLeaves() != LiteLightsOptions.SnowyLeavesLook.OFF,
                RenderSettings.VisualSnow.of(
                    LiteLightsOptions.VISUAL_SNOW.on(),
                    MatchingMods.isOurs(LiteLightsOptions.SNOW_ON_BLOCKS),
                    MatchingMods.isOurs(LiteLightsOptions.SNOW_DRIPS),
                    LiteLightsOptions.SNOW_UNDER_TREES.on(),
                    LiteLightsOptions.SNOW_UNDER_OVERHANGS.on(),
                    MatchingMods.snowyLeaves() == LiteLightsOptions.SnowyLeavesLook.TOPS
                        ? RenderSettings.SnowyLeavesLook.TOPS : RenderSettings.SnowyLeavesLook.WHOLE,
                    LiteLightsOptions.SNOWY_GRASS.on(),
                    LiteLightsOptions.MORE_SNOWFLAKES.on()),
                AlwaysOn.GROUPED_DROPS.isOn()),
            new RenderSettings.Outlines(
                LiteLightsOptions.OUTLINES.on(),
                RenderSettings.GlowColour.valueOf(LiteLightsOptions.OUTLINE_COLOUR.get().name()),
                LiteLightsOptions.OUTLINE_INTENSITY.value(),
                LiteLightsOptions.OUTLINE_SIZE.value(),
                LiteLightsOptions.OUTLINE_SATURATION.value(),
                LiteLightsOptions.OUTLINE_DIFFUSION.value(),
                LiteLightsOptions.OUTLINE_WORN_ARMOUR.on(),
                LiteLightsOptions.OUTLINE_HIDE_SHIMMER.on(),
                LiteLightsOptions.OUTLINE_TRIM_COLOURS.on(),
                LiteLightsOptions.OUTLINES_IN_MENUS.on(),
                LiteLightsOptions.OUTLINE_MENU_SIZE.value()),
            new RenderSettings.Shapes(
                LiteLightsOptions.SHAPED_WORN_ARMOUR.on(),
                LiteLightsOptions.SHAPED_ANIMAL_GEAR.on(),
                LiteLightsOptions.SHAPED_CLOTHING.on(),
                MatchingMods.isOurs(LiteLightsOptions.SHAPED_PLAYER_SKINS),
                LiteLightsOptions.SHAPED_LAYER_THICKNESS.value(),
                LiteLightsOptions.SHAPED_LAYER_DISTANCE.value(),
                LiteLightsOptions.SHAPED_MACE.on(),
                LiteLightsOptions.SHAPED_LADDERS.on(),
                LiteLightsOptions.SHAPED_RAILS.on(),
                LiteLightsOptions.SHAPED_SUGAR_CANE.on(),
                LiteLightsOptions.SHAPED_FLAT_BLOCKS.on(),
                LiteLightsOptions.SHAPED_BLOCK_THICKNESS.value(),
                extras()),
            new RenderSettings.Dimensions(
                LiteLightsOptions.NETHER_ASH_HAZE.on(),
                LiteLightsOptions.END_HAZE.on(),
                LiteLightsOptions.END_SKY_GLOW.on(),
                LiteLightsOptions.END_TINT.on(),
                LiteLightsOptions.END_MOTES.on(),
                LiteLightsOptions.END_MIST.on()),
            PreviewTime.overrideDayTime().orElse(RenderSettings.NO_PREVIEW)
        );
    }

    private static RenderSettings.Storm storm(LiteLightsOptions.StormType type) {
        LiteLightsOptions.StormRows rows = LiteLightsOptions.storm(type);
        return new RenderSettings.Storm(RenderSettings.StormFog.valueOf(rows.fog().get().name()),
            rows.clouds().get() == LiteLightsOptions.StormClouds.FOLLOW_DENSITY);
    }

    private static RenderSettings.GradeSchedule gradeSchedule() {
        return switch (LiteLightsOptions.GRADE_SCHEDULE.get()) {
            case OFF -> RenderSettings.GradeSchedule.OFF;
            case ALL_DAY -> RenderSettings.GradeSchedule.ALL_DAY;
            case BY_TIME_OF_DAY -> RenderSettings.GradeSchedule.BY_TIME_OF_DAY;
        };
    }

    private static RenderSettings.Grade grade(GradeTime time) {
        ColourGrade grade = LiteLightsOptions.grade(time);
        return new RenderSettings.Grade(
            grade.exposure().value(), grade.contrast().value(), grade.shadows().value(), grade.midtones().value(),
            grade.highlights().value(), grade.saturation().value(), grade.vibrance().value(), grade.hueShift().value(),
            grade.temperature().value(), grade.tint().value(), grade.redStrength().value(), grade.greenStrength().value(),
            grade.blueStrength().value(), grade.redHue().value(), grade.greenHue().value(), grade.blueHue().value());
    }

    private static RenderSettings.Extras extras() {
        return new RenderSettings.Extras(
            scattered(LiteLightsOptions.CACTUS_ARMS, LiteLightsOptions.CACTUS_ARMS_AMOUNT),
            scattered(LiteLightsOptions.TREE_BRANCHES, LiteLightsOptions.TREE_BRANCHES_AMOUNT),
            scattered(LiteLightsOptions.TREE_ROOTS, LiteLightsOptions.TREE_ROOTS_AMOUNT),
            scattered(LiteLightsOptions.TREE_KNOTS, LiteLightsOptions.TREE_KNOTS_AMOUNT),
            scattered(LiteLightsOptions.TREE_FUNGI, LiteLightsOptions.TREE_FUNGI_AMOUNT),
            scattered(LiteLightsOptions.TREE_TWIGS, LiteLightsOptions.TREE_TWIGS_AMOUNT),
            scattered(LiteLightsOptions.PEBBLES, LiteLightsOptions.PEBBLES_AMOUNT),
            scattered(LiteLightsOptions.HANGING_THREADS, LiteLightsOptions.HANGING_THREADS_AMOUNT),
            scattered(LiteLightsOptions.COBWEB_CORNERS, LiteLightsOptions.COBWEB_CORNERS_AMOUNT),
            scattered(LiteLightsOptions.SMALL_ICICLES, LiteLightsOptions.SMALL_ICICLES_AMOUNT),
            scattered(LiteLightsOptions.SEA_LIFE, LiteLightsOptions.SEA_LIFE_AMOUNT));
    }

    private static RenderSettings.Scattered scattered(BoolOption row, FloatOption amount) {
        return new RenderSettings.Scattered(row.on(), amount.value());
    }
}
