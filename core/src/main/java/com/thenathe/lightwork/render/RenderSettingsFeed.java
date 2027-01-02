package com.thenathe.lightwork.render;

import com.thenathe.lightwork.config.AlwaysOn;
import com.thenathe.lightwork.config.BoolOption;
import com.thenathe.lightwork.config.FloatOption;
import com.thenathe.lightwork.config.LightworkConfig;
import com.thenathe.lightwork.config.LightworkOptions.ColourGrade;
import com.thenathe.lightwork.config.LightworkOptions.GradeTime;
import com.thenathe.lightwork.config.LightingPlan;
import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.config.MatchingMods;
import com.thenathe.lightwork.config.OptionValues;
import com.thenathe.lightwork.config.PreviewTime;
import com.thenathe.lightwork.config.ShadowReach;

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
        long changeCount = LightworkConfig.registry().changeCount();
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
                RenderSettings.AntiAliasing.valueOf(LightworkOptions.ANTI_ALIASING.get().name()),
                LightworkOptions.WORLD_COLOURS.on() && AlwaysOn.MODDED_BIOME_FOG.isOn(),
                RenderSettings.Upscaling.valueOf(LightworkOptions.UPSCALING.get().name()),
                LightworkOptions.RENDER_SCALE.value(),
                LightworkOptions.UPSCALE_SHARPNESS.value()),
            new RenderSettings.PixelLock(LightworkOptions.PIXEL_LOCK_SUNBEAMS.on()),
            new RenderSettings.Sky(
                RenderSettings.SkyPalette.valueOf(LightworkOptions.SKY_PALETTE.get().name()),
                LightworkOptions.FALLING_STARS.on(),
                RenderSettings.CloudStyle.valueOf(LightworkOptions.CLOUDS.get().name()),
                LightworkOptions.CLOUD_LAYERS.value(),
                LightworkOptions.CLOUD_REACH.value(),
                LightworkOptions.CLOUD_SHADOWS.on()),
            new RenderSettings.Fog(
                RenderSettings.FogLook.valueOf(LightworkOptions.FOG_LOOK.get().name()),
                LightworkOptions.FOG_DENSITY.value(),
                LightworkOptions.MIST_BANKS.on(),
                RenderSettings.MistWisps.valueOf(LightworkOptions.MIST_WISPS.get().name()),
                LightworkOptions.BIOME_HAZE_TINT.value(),
                LightworkOptions.SUN_GLOW.value()),
            new RenderSettings.Lighting(
                LightworkOptions.HALO.on(),
                LightworkOptions.HALO_STRENGTH.value(),
                LightworkOptions.GLOW_HEAT.on(),
                LightworkOptions.SUNBEAMS.on(),
                LightworkOptions.SUNBEAM_STRENGTH.value(),
                LightworkOptions.UNDERWATER_SUNBEAMS.on(),
                LightworkOptions.SUNBEAM_STRENGTH.value() * LightworkOptions.UNDERWATER_SUNBEAM_SHARE,
                RenderSettings.SunbeamQuality.valueOf(LightworkOptions.SUNBEAM_QUALITY.effective().name()),
                LightworkOptions.GLINT_WATER.on(),
                RenderSettings.WaterSparkle.valueOf(LightworkOptions.WATER_SPARKLE.get().name()),
                LightworkOptions.GLINT_ICE_SNOW.on(),
                LightworkOptions.GLINT_METAL_GLASS.on(),
                LightworkOptions.GLINT_SAND_STONE.on(),
                LightworkOptions.SUBMERGED_GLINT.on(),
                LightworkOptions.GLINT_WATER_SOFTNESS.value(),
                LightworkOptions.GLINT_WATER_INTENSITY.value(),
                LightworkOptions.GLINT_GROUND_SOFTNESS.value(),
                LightworkOptions.GLINT_GROUND_INTENSITY.value(),
                LightworkOptions.NIGHT_TONE.on(),
                LightworkOptions.GLINT_ORES.on(),
                LightworkOptions.HEAT_SHIMMER.on(),
                RenderSettings.OreSparkle.valueOf(LightworkOptions.ORE_SPARKLE.get().name()),
                LightworkOptions.SUNBEAM_QUICK_EDGES.on(),
                // Quick sunbeam shadows read one texel of the shadow map instead of four, and there is no map now.
                false,
                LightworkOptions.LAMP_SHAFTS.on(),
                LightworkOptions.SUNBEAM_LANDING.on(),
                LightworkOptions.SUNBEAM_FRAMES.value()),
            new RenderSettings.ColorGrading(
                gradeSchedule(),
                grade(GradeTime.ALL_DAY),
                grade(GradeTime.DAWN),
                grade(GradeTime.MIDDAY),
                grade(GradeTime.DUSK),
                grade(GradeTime.NIGHT),
                RenderSettings.ToneCurve.valueOf(LightworkOptions.TONE_CURVE.get().name())),
            new RenderSettings.Shadows(
                LightingPlan.anySun(OptionValues.LIVE),
                RenderSettings.LightModel.valueOf(LightworkOptions.LIGHT_MODEL.get().name()),
                LightworkOptions.SHADOW_DARKNESS.value(),
                LightworkOptions.SUN_BRIGHTNESS.value(),
                LightworkOptions.SUNLIGHT_COLOUR.value(),
                ShadowReach.fadedOut(OptionValues.LIVE),
                ShadowReach.ofLand(OptionValues.LIVE),
                LightingPlan.mobsInSun(OptionValues.LIVE),
                LightingPlan.mobsByTorches(OptionValues.LIVE),
                LightingPlan.mobDistance(OptionValues.LIVE),
                LightworkOptions.SHADOWS_IN_WATER.on(),
                RenderSettings.FarShadows.valueOf(LightworkOptions.FAR_SHADOWS.get().name()),
                LightingPlan.sunMethod(OptionValues.LIVE)),
            new RenderSettings.Water(
                RenderSettings.WaterPalette.valueOf(LightworkOptions.WATER_PALETTE.get().name()),
                RenderSettings.ReflectionKind.valueOf(LightworkOptions.REFLECTION_KIND.get().name()),
                LightworkOptions.WATER_MIRRORS.on(),
                LightworkOptions.ICE_MIRRORS.on(),
                LightworkOptions.SMOOTH_MIRRORS.on(),
                LightworkOptions.REFLECTION_REACH.value(),
                RenderSettings.MirrorDetail.valueOf(LightworkOptions.MIRROR_DETAIL.get().name()),
                LightworkOptions.MIRROR_STRENGTH.value(),
                LightworkOptions.BIOME_DEPTH_COLOUR.on(),
                LightworkOptions.EDGE_FOAM.on(),
                LightworkOptions.EDGE_FOAM_BLOCKS_ONLY.on(),
                LightworkOptions.FOAM_MIN_BLOCKS.value(),
                RenderSettings.FoamMotion.valueOf(LightworkOptions.FOAM_MOTION.get().name()),
                LightworkOptions.LAVA_CRUST.on(),
                LightworkOptions.LAVA_CRUST_UNDERGROUND.on(),
                LightworkOptions.NETHER_LAVA_CRUST.on(),
                LightworkOptions.FLOATING_LEAVES.on(),
                LightworkOptions.CAUSTICS.on(),
                LightworkOptions.UNDERWATER_BLUR.on(),
                LightworkOptions.LARGE_WATER_TEXTURES.on(),
                LightworkOptions.LARGE_TEXTURE_SCALE.value(),
                RenderSettings.JumpSplash.valueOf(LightworkOptions.JUMP_SPLASH.get().name()),
                LightworkOptions.OCEAN_WAVES.on(),
                LightworkOptions.SHORE_RUN_UP.value(),
                RenderSettings.ShoreFilm.valueOf(LightworkOptions.SHORE_FILM.get().name()),
                LightworkOptions.WAVE_FOAM.value(),
                LightworkOptions.WAKES.on(),
                LightworkOptions.WAKE_STRENGTH.value(),
                LightworkOptions.WAKE_FOAM.on()),
            new RenderSettings.Vegetation(
                LightworkOptions.SWAY_GRASS.on(),
                LightworkOptions.SWAY_PLANTS.on(),
                LightworkOptions.SWAY_LEAVES.on(),
                MatchingMods.isOurs(LightworkOptions.SWAY_LANTERNS),
                LightworkOptions.GROUND_LEAVES.on()),
            new RenderSettings.Particles(
                RenderSettings.ParticleDensity.valueOf(LightworkOptions.PARTICLE_DENSITY.get().name()),
                LightworkOptions.FIREFLY_SWARMS.on(),
                RenderSettings.DustAmount.valueOf(LightworkOptions.DUST_ABOVE_GROUND.get().name()),
                RenderSettings.DustAmount.valueOf(LightworkOptions.DUST_BELOW_GROUND.get().name()),
                LightworkOptions.POLLEN.on(),
                LightworkOptions.SPORES.on(),
                LightworkOptions.ENHANCED_FIRE.on(),
                LightworkOptions.ENHANCED_FIRE.on() && LightworkOptions.EMBER_VEINS.on(),
                LightworkOptions.ENHANCED_FIRE.on() && LightworkOptions.BURN_MARKS.on(),
                LightworkOptions.ENHANCED_WATER.on(),
                RenderSettings.SpawnDistance.valueOf(LightworkOptions.PARTICLE_DISTANCE.get().name()),
                RenderSettings.DistanceFill.valueOf(LightworkOptions.PARTICLE_DISTANCE_FILL.get().name()),
                LightworkOptions.FALLING_LEAVES.on()),
            new RenderSettings.Weather(
                RenderSettings.PrecipitationLook.valueOf(LightworkOptions.PRECIPITATION.get().name()),
                RenderSettings.WeatherDensity.valueOf(LightworkOptions.WEATHER_DENSITY.get().name()),
                LightworkOptions.RAIN_MIST.on(),
                LightworkOptions.DRIFTING_SAND.on(),
                LightworkOptions.SAND_DRIFTS.on(),
                LightworkOptions.SANDSTORMS.on(),
                LightworkOptions.STORM_ATMOSPHERE.on(),
                LightworkOptions.POLAR_LIGHTS.on(),
                LightworkOptions.METEOR_NIGHTS.on(),
                LightworkOptions.FAR_FIREWORKS.on(),
                RenderSettings.SpawnDistance.valueOf(LightworkOptions.WEATHER_DISTANCE.get().name()),
                RenderSettings.DistanceFill.valueOf(LightworkOptions.WEATHER_DISTANCE_FILL.get().name()),
                LightworkOptions.RAIN_DRIPS.on(),
                LightworkOptions.WALL_STREAKS.on(),
                new RenderSettings.Glass(
                    LightworkOptions.GLASS_WEATHER.on(),
                    AlwaysOn.GLASS_FROST.isOn(),
                    AlwaysOn.GLASS_DUST.isOn()),
                new RenderSettings.Storms(
                    new RenderSettings.Lightning(MatchingMods.isOurs(LightworkOptions.CLOUD_LIGHTNING), MatchingMods.isOurs(LightworkOptions.BRANCHING_LIGHTNING)),
                    storm(LightworkOptions.StormType.RAIN),
                    storm(LightworkOptions.StormType.THUNDERSTORM),
                    storm(LightworkOptions.StormType.SNOW),
                    storm(LightworkOptions.StormType.BLIZZARD),
                    storm(LightworkOptions.StormType.SANDSTORM),
                    storm(LightworkOptions.StormType.HABOOB)),
                LightworkOptions.PUDDLES.on(),
                LightworkOptions.RAINBOWS.on(),
                MatchingMods.snowyLeaves() != LightworkOptions.SnowyLeavesLook.OFF,
                RenderSettings.VisualSnow.of(
                    LightworkOptions.VISUAL_SNOW.on(),
                    MatchingMods.isOurs(LightworkOptions.SNOW_ON_BLOCKS),
                    MatchingMods.isOurs(LightworkOptions.SNOW_DRIPS),
                    LightworkOptions.SNOW_UNDER_TREES.on(),
                    LightworkOptions.SNOW_UNDER_OVERHANGS.on(),
                    MatchingMods.snowyLeaves() == LightworkOptions.SnowyLeavesLook.TOPS
                        ? RenderSettings.SnowyLeavesLook.TOPS : RenderSettings.SnowyLeavesLook.WHOLE,
                    LightworkOptions.SNOWY_GRASS.on(),
                    LightworkOptions.MORE_SNOWFLAKES.on()),
                AlwaysOn.GROUPED_DROPS.isOn()),
            new RenderSettings.Outlines(
                LightworkOptions.OUTLINES.on(),
                RenderSettings.GlowColour.valueOf(LightworkOptions.OUTLINE_COLOUR.get().name()),
                LightworkOptions.OUTLINE_INTENSITY.value(),
                LightworkOptions.OUTLINE_SIZE.value(),
                LightworkOptions.OUTLINE_SATURATION.value(),
                LightworkOptions.OUTLINE_DIFFUSION.value(),
                LightworkOptions.OUTLINE_WORN_ARMOUR.on(),
                LightworkOptions.OUTLINE_HIDE_SHIMMER.on(),
                LightworkOptions.OUTLINE_TRIM_COLOURS.on(),
                LightworkOptions.OUTLINES_IN_MENUS.on(),
                LightworkOptions.OUTLINE_MENU_SIZE.value()),
            new RenderSettings.Shapes(
                LightworkOptions.SHAPED_WORN_ARMOUR.on(),
                LightworkOptions.SHAPED_ANIMAL_GEAR.on(),
                LightworkOptions.SHAPED_CLOTHING.on(),
                MatchingMods.isOurs(LightworkOptions.SHAPED_PLAYER_SKINS),
                LightworkOptions.SHAPED_LAYER_THICKNESS.value(),
                LightworkOptions.SHAPED_LAYER_DISTANCE.value(),
                LightworkOptions.SHAPED_MACE.on(),
                LightworkOptions.SHAPED_LADDERS.on(),
                LightworkOptions.SHAPED_RAILS.on(),
                LightworkOptions.SHAPED_SUGAR_CANE.on(),
                LightworkOptions.SHAPED_FLAT_BLOCKS.on(),
                LightworkOptions.SHAPED_BLOCK_THICKNESS.value(),
                extras()),
            new RenderSettings.Dimensions(
                LightworkOptions.NETHER_ASH_HAZE.on(),
                LightworkOptions.END_HAZE.on(),
                LightworkOptions.END_SKY_GLOW.on(),
                LightworkOptions.END_TINT.on(),
                LightworkOptions.END_MOTES.on(),
                LightworkOptions.END_MIST.on()),
            PreviewTime.overrideDayTime().orElse(RenderSettings.NO_PREVIEW)
        );
    }

    private static RenderSettings.Storm storm(LightworkOptions.StormType type) {
        LightworkOptions.StormRows rows = LightworkOptions.storm(type);
        return new RenderSettings.Storm(RenderSettings.StormFog.valueOf(rows.fog().get().name()),
            rows.clouds().get() == LightworkOptions.StormClouds.FOLLOW_DENSITY);
    }

    private static RenderSettings.GradeSchedule gradeSchedule() {
        return switch (LightworkOptions.GRADE_SCHEDULE.get()) {
            case OFF -> RenderSettings.GradeSchedule.OFF;
            case ALL_DAY -> RenderSettings.GradeSchedule.ALL_DAY;
            case BY_TIME_OF_DAY -> RenderSettings.GradeSchedule.BY_TIME_OF_DAY;
        };
    }

    private static RenderSettings.Grade grade(GradeTime time) {
        ColourGrade grade = LightworkOptions.grade(time);
        return new RenderSettings.Grade(
            grade.exposure().value(), grade.contrast().value(), grade.shadows().value(), grade.midtones().value(),
            grade.highlights().value(), grade.saturation().value(), grade.vibrance().value(), grade.hueShift().value(),
            grade.temperature().value(), grade.tint().value(), grade.redStrength().value(), grade.greenStrength().value(),
            grade.blueStrength().value(), grade.redHue().value(), grade.greenHue().value(), grade.blueHue().value());
    }

    private static RenderSettings.Extras extras() {
        return new RenderSettings.Extras(
            scattered(LightworkOptions.CACTUS_ARMS, LightworkOptions.CACTUS_ARMS_AMOUNT),
            scattered(LightworkOptions.TREE_BRANCHES, LightworkOptions.TREE_BRANCHES_AMOUNT),
            scattered(LightworkOptions.TREE_ROOTS, LightworkOptions.TREE_ROOTS_AMOUNT),
            scattered(LightworkOptions.TREE_KNOTS, LightworkOptions.TREE_KNOTS_AMOUNT),
            scattered(LightworkOptions.TREE_FUNGI, LightworkOptions.TREE_FUNGI_AMOUNT),
            scattered(LightworkOptions.TREE_TWIGS, LightworkOptions.TREE_TWIGS_AMOUNT),
            scattered(LightworkOptions.PEBBLES, LightworkOptions.PEBBLES_AMOUNT),
            scattered(LightworkOptions.HANGING_THREADS, LightworkOptions.HANGING_THREADS_AMOUNT),
            scattered(LightworkOptions.COBWEB_CORNERS, LightworkOptions.COBWEB_CORNERS_AMOUNT),
            scattered(LightworkOptions.SMALL_ICICLES, LightworkOptions.SMALL_ICICLES_AMOUNT),
            scattered(LightworkOptions.SEA_LIFE, LightworkOptions.SEA_LIFE_AMOUNT));
    }

    private static RenderSettings.Scattered scattered(BoolOption row, FloatOption amount) {
        return new RenderSettings.Scattered(row.on(), amount.value());
    }
}
