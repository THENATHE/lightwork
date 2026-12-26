package com.thenathe.litelights.config;

import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import java.util.List;

/**
 * The settings of lamps, the Realtime and Ray Traced sun, bounced light and surfaces, which came with
 * Vibrancy: Vulkanized, and the rows that only exist since the two mods' settings are one list. The
 * choices both drive, {@link LiteLightsOptions#LIGHTING_MODE} and {@link LiteLightsOptions#MOB_SHADOWS},
 * are with the shadows in {@link LiteLightsOptions}. What they come to is in {@link LightingPlan}, and
 * {@link VibrancySwitches} hands it to Vibrancy's renderer under its old names.
 *
 * <p>{@link SettingsLayout} says where the rows are. How to add one is in docs/SETTINGS-API.md.
 */
public final class LightOptions {
    /** The state of these is reported by Vibrancy's renderer (VibrancySwitches). */
    static final String RAY_TRACING_FEATURE = "ray_tracing";
    static final String TRACED_SUN_FEATURE = "ray_traced_sun";
    static final String TRACED_MOBS_FEATURE = "ray_traced_mobs";
    /** Rays for sunbeams and lamp shafts, which need {@link #RAY_TRACING_FEATURE} and can fail on their own (LIGHT_SHAFTS). */
    static final String TRACED_SUNBEAMS_FEATURE = "ray_traced_sunbeams";
    /** Rays for reflections, which need {@link #RAY_TRACING_FEATURE} and can fail on their own. */
    static final String TRACED_REFLECTIONS_FEATURE = "ray_traced_reflections";
    static final String BOUNCED_LIGHT_FEATURE = "bounced_light";
    static final String TRACED_BOUNCES_FEATURE = "ray_traced_bounced_light";
    static final String SMOOTH_LIGHT_FEATURE = "smooth_light";
    static final String HELD_LIGHTS_FEATURE = "held_lights";
    static final String SHINE_FEATURE = "shine";
    static final String RELIEF_FEATURE = "relief";
    static final String RELIEF_EDGES_FEATURE = "relief_edges";

    static {
        Feature.of(TRACED_SUNBEAMS_FEATURE).stateFrom(() -> {
            RowState rays = Feature.of(RAY_TRACING_FEATURE).state();
            return rays instanceof RowState.Ready ? Feature.of("light_shafts").state() : rays;
        });
        Feature.of(TRACED_REFLECTIONS_FEATURE).stateFrom(() -> {
            RowState rays = Feature.of(RAY_TRACING_FEATURE).state();
            return rays instanceof RowState.Ready ? Feature.of("traced_reflections").state() : rays;
        });
    }

    private LightOptions() {
    }

    /** Which sun and moon shadows go with ray traced torches. */
    public enum TracedSun { REALTIME, LITE, OFF, RAY_TRACED }

    public enum BouncedLight { OFF, ON, RAY_TRACED }

    /** What happens to the game's own round shadow below a mob. */
    public enum RoundShadows { HIDE_WHERE_REAL, ALWAYS_HIDE, KEEP }

    /** How mobs' shadows by ray traced torches are made. */
    public enum MobShadowMethod { SHADOW_MAPS, RAY_TRACED }

    public enum RaysPerShadow {
        RAYS_1(1), RAYS_2(2), RAYS_4(4), RAYS_8(8), RAYS_16(16);

        private final int count;

        RaysPerShadow(int count) {
            this.count = count;
        }

        public int count() {
            return count;
        }

        /** The one with the most rays that aren't more than {@code count}. */
        static RaysPerShadow closestTo(int count) {
            RaysPerShadow closest = RAYS_1;
            for (RaysPerShadow choice : values()) {
                if (choice.count <= count) {
                    closest = choice;
                }
            }
            return closest;
        }
    }

    /** Simple: highlights of lamps on metal and shiny blocks. Full: also reflections of all lights and the sky at shallow angles. */
    public enum Shine { OFF, SIMPLE, FULL }

    /** How textures get their relief: from light coming from the side, from bumps, or with real depth, alone or with side light. */
    public enum Relief { OFF, SIDE_LIGHT, BUMPS, DEEP, DEEP_SIDE_LIGHT }

    // General

    /** Vibrancy's switch for all it draws. LiteLights has none, so a switch for the whole mod is still to come. */
    public static final BoolOption ADDED_LIGHTS = onOff("general.enabled", true).at(Pages.GENERAL, "everything").register();

    // Light and shadows

    public static final EnumOption<TracedSun> TRACED_SUN = choice("lighting.traced_sun", TracedSun.class, TracedSun.REALTIME)
            .at(Pages.SHADOWS, "light_and_shadows").cost(Cost.HIGH)
            .choiceCost(TracedSun.OFF, Cost.FREE).choiceFeature(TracedSun.LITE, "shadows")
            .choiceFeature(TracedSun.RAY_TRACED, TRACED_SUN_FEATURE)
            .enabledWhen(LightOptions::rayTraced).register();
    public static final BoolOption TORCH_SHADOWS = onOff("lights.torch_shadows", true)
            .at(Pages.SHADOWS, "light_and_shadows").cost(Cost.HIGH)
            .forcedWhen(LightOptions::rayTraced, true, "litelights.tag.always_with_ray_traced").register();
    public static final BoolOption DYNAMIC_SHADOWS = onOff("lights.dynamic_shadows", true)
            .at(Pages.SHADOWS, "light_and_shadows").cost(Cost.MEDIUM)
            .needsMod(RequiredMod.LAMB_DYNAMIC_LIGHTS).enabledWhen(LightingPlan::torchShadows).notBuilt().register();
    /** Has Vibrancy draw the lights itself. LambDynamicLights only says what glows, once the player has switched its lights off. */
    public static final BoolOption DRAW_HELD_LIGHTS = onOff("lights.draw_held", false)
            .at(Pages.SHADOWS, "light_and_shadows").feature(HELD_LIGHTS_FEATURE).cost(Cost.MEDIUM)
            .needsMod(RequiredMod.LAMB_DYNAMIC_LIGHTS).enabledWhen(LightingPlan::torchShadows).notBuilt().register();
    public static final BoolOption HIDE_OWN_SHADOW = onOff("lights.hide_own_shadow", true)
            .at(Pages.SHADOWS, "light_and_shadows").needsMod(RequiredMod.LAMB_DYNAMIC_LIGHTS)
            .enabledWhen(LightOptions::heldLightsShadeMobs).notBuilt().register();

    // Lamps, and the light of the Realtime sun

    public static final FloatOption BRIGHTNESS = percent("lights.brightness", 0.1F, 2.0F, 0.05F)
            .at(Pages.SHADOWS, "light").enabledWhen(LightOptions::anyLampOrGlow).register();
    public static final FloatOption FLICKER = percent("lights.flicker", 0.0F, 2.0F, 0.05F)
            .at(Pages.SHADOWS, "light").enabledWhen(LightOptions::anyLampOrGlow).register();
    public static final BoolOption SMALL_GLOW = onOff("lights.small_glow", true)
            .at(Pages.SHADOWS, "light").cost(Cost.LOW).register();
    public static final FloatOption SUNLIGHT_BRIGHTNESS = percent("lights.sunlight_brightness", 0.0F, 2.0F, 0.05F)
            .at(Pages.SHADOWS, "light").enabledWhen(LightingPlan::realtimeSun).register();
    public static final BoolOption ON_WATER_AND_GLASS = onOff("lights.on_water_and_glass", true)
            .at(Pages.SHADOWS, "light").cost(Cost.LOW)
            .enabledWhen(values -> anyLampOrGlow(values) || LightingPlan.realtimeSun(values)).register();
    public static final BoolOption COLOURED_SUNLIGHT = onOff("lights.coloured_sunlight", true)
            .at(Pages.SHADOWS, "light").cost(Cost.LOW).enabledWhen(LightingPlan::realtimeSun).register();
    public static final BoolOption SMOOTH_LIGHT = onOff("lights.smooth", false)
            .at(Pages.SHADOWS, "light").feature(SMOOTH_LIGHT_FEATURE).cost(Cost.LOW).register();

    // Bounced light

    public static final EnumOption<BouncedLight> BOUNCE = choice("lighting.bounce", BouncedLight.class, BouncedLight.OFF)
            .at(Pages.SHADOWS, "bounced_light").feature(BOUNCED_LIGHT_FEATURE).cost(Cost.HIGH).choiceCost(BouncedLight.OFF, Cost.FREE)
            .choiceFeature(BouncedLight.RAY_TRACED, TRACED_BOUNCES_FEATURE).detail(LightDetails::bounce).register();
    public static final FloatOption BOUNCE_STRENGTH = percent("lighting.bounce_strength", 0.25F, 2.0F, 0.05F)
            .at(Pages.SHADOWS, "bounced_light").feature(BOUNCED_LIGHT_FEATURE).enabledWhen(LightOptions::bounces).register();
    /** Of 96 rays for each block with On, and of 192 for each spot of a surface with Ray Traced. */
    public static final FloatOption BOUNCE_RAYS = percent("lighting.bounce_rays", 0.25F, 4.0F, 0.25F)
            .at(Pages.SHADOWS, "bounced_light").feature(BOUNCED_LIGHT_FEATURE).enabledWhen(LightOptions::bounces)
            .detail(LightDetails::bounceRays).setOnRelease().notBuilt().register();
    public static final IntOption BOUNCES = IntOption.startingAt(
                    new NamedStep("automatic", "litelights.option.lighting.bounces.automatic"), "lighting.bounces", 1, 6, 1)
            .followsDefault().needsMod(RequiredMod.SODIUM)
            .at(Pages.SHADOWS, "bounced_light").feature(BOUNCED_LIGHT_FEATURE).enabledWhen(LightOptions::bounces)
            .lowestLabel(LightDetails::automaticBounces).detail(LightDetails::bounces).setOnRelease().notBuilt().register();

    // Mobs

    public static final BoolOption CHESTS = onOff("shadows.chests", true).slowDefault(false)
            .at(Pages.SHADOWS, "mobs").cost(Cost.LOW)
            .enabledWhen(values -> LightingPlan.anyLamp(values) || LightingPlan.realtimeSun(values)).register();
    /** Lamps use half of it, the sun and moon all of it up to {@link LightingPlan#LONGEST_SUN_MOB_DISTANCE}. */
    public static final IntOption MOB_DISTANCE = IntOption.builder("shadows.mob_distance", 64, 8, 192, 8).slowDefault(32)
            .at(Pages.SHADOWS, "mobs").cost(Cost.MEDIUM).format(ValueFormat.BLOCKS)
            .enabledWhen(values -> anyShadow(values) && values.get(LiteLightsOptions.MOB_SHADOWS) != LiteLightsOptions.MobShadows.OFF)
            .detail(LightDetails::mobDistance).register();
    public static final EnumOption<RoundShadows> ROUND_SHADOWS = EnumOption.builder("shadows.round", RoundShadows.class,
                    RoundShadows.HIDE_WHERE_REAL)
            .followsDefault().at(Pages.SHADOWS, "mobs")
            .enabledWhen(LightOptions::anyShadow).register();
    public static final BoolOption SUNLIGHT_ON_MOBS = onOff("lights.sunlight_on_mobs", true)
            .at(Pages.SHADOWS, "mobs").cost(Cost.LOW).enabledWhen(LightingPlan::realtimeSun).register();
    public static final BoolOption EVEN_MOB_SHADING = onOff("lights.even_mob_shading", false)
            .at(Pages.SHADOWS, "mobs").register();

    // Ray traced shadows

    public static final EnumOption<RaysPerShadow> RAYS = choice("shadows.rays", RaysPerShadow.class, RaysPerShadow.RAYS_1)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.HIGH).choiceCost(RaysPerShadow.RAYS_1, Cost.FREE)
            .enabledWhen(LightOptions::rayTraced).notBuilt().register();
    /** How large a lamp counts as, which is how soft its shadows get. */
    public static final FloatOption LIGHT_SIZE = FloatOption.builder("shadows.light_size", 0.15F, 0.05F, 0.5F, 0.05F)
            .followsDefault().needsMod(RequiredMod.SODIUM)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).format(ValueFormat.BLOCKS)
            .enabledWhen(values -> rayTraced(values) && values.get(RAYS) != RaysPerShadow.RAYS_1).setOnRelease().notBuilt().register();
    public static final EnumOption<MobShadowMethod> MOBS_TRACED = choice("shadows.mobs_traced", MobShadowMethod.class,
                    MobShadowMethod.SHADOW_MAPS)
            .at(Pages.SHADOWS, "ray_traced").feature(TRACED_MOBS_FEATURE).cost(Cost.MEDIUM)
            .enabledWhen(LightOptions::rayTraced)
            .forcedWhen(LightingPlan::tracesEverything, MobShadowMethod.RAY_TRACED, "litelights.tag.all_ray_traced").notBuilt().register();
    public static final IntOption TRACED_MOST = number("shadows.traced_most", 32, 8, 8, 400, 8)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.HIGH).enabledWhen(LightOptions::choosesLampsToTrace)
            .lockedTagWhen(LightingPlan::tracesEverything, "litelights.tag.all_ray_traced").register();
    public static final IntOption TRACED_DISTANCE = number("shadows.traced_distance", 48, 24, 8, 256, 8)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.HIGH).format(ValueFormat.BLOCKS)
            .enabledWhen(LightOptions::choosesLampsToTrace)
            .lockedTagWhen(LightingPlan::tracesEverything, "litelights.tag.all_ray_traced").register();
    /** Only where a shadow map leaves open whether a spot is lit. */
    public static final BoolOption RAYS_AT_EDGES = onOff("shadows.rays_at_edges", true)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).enabledWhen(LightOptions::rayTraced)
            .forcedWhen(LightingPlan::tracesEverything, false, "litelights.tag.all_ray_traced").register();
    /** The same for the sun and moon, by LiteLights' map of them. */
    public static final BoolOption SUN_RAYS_AT_EDGES = onOff("shadows.sun_rays_at_edges", false)
            .at(Pages.SHADOWS, "ray_traced").feature(TRACED_SUN_FEATURE).enabledWhen(LightOptions::tracedSun)
            .forcedWhen(LightingPlan::tracesEverything, false, "litelights.tag.all_ray_traced").register();
    /** Rays as far as shadows reach, for lamps and mobs as well, and no shadow map but those of far terrain. */
    public static final BoolOption SUN_TRACED_EVERYWHERE = onOff("shadows.sun_traced_everywhere", false)
            .at(Pages.SHADOWS, "ray_traced").feature(TRACED_SUN_FEATURE).cost(Cost.HIGH).enabledWhen(LightOptions::tracedSun).register();

    // Fine tuning

    public static final IntOption MOST_LIGHTS = number("lights.most", 400, 200, 25, 1000, 25)
            .at(Pages.SHADOWS, "fine_tuning").cost(Cost.HIGH).enabledWhen(LightingPlan::anyLamp).register();
    /** Lamps in places that are sealed off from the camera, and the sun where the sky can't be seen. The picture is the same. */
    public static final BoolOption SKIP_HIDDEN = onOff("lights.skip_hidden", true)
            .at(Pages.SHADOWS, "fine_tuning").enabledWhen(values -> LightingPlan.anyLamp(values) || LightingPlan.realtimeSun(values)).register();
    public static final IntOption REDRAWS = number("lights.redraws", 8, 4, 1, 32, 1)
            .at(Pages.SHADOWS, "fine_tuning").cost(Cost.MEDIUM).enabledWhen(LightOptions::drawsLampMaps)
            .lockedTagWhen(LightingPlan::tracesEverything, "litelights.tag.all_ray_traced").register();
    /** Every surface once for all lamps on it, instead of once for each. The last digit of a colour can differ, which is why it can be switched off. */
    public static final BoolOption TOGETHER = onOff("lights.together", true)
            .at(Pages.SHADOWS, "fine_tuning").enabledWhen(LightingPlan::anyLamp).register();
    /** Because of animated textures such as water. */
    public static final IntOption MOVING_REDRAWS = number("lights.moving_redraws", 8, 2, 0, 32, 1)
            .at(Pages.SHADOWS, "fine_tuning").cost(Cost.MEDIUM).enabledWhen(LightOptions::drawsLampMaps)
            .lockedTagWhen(LightingPlan::tracesEverything, "litelights.tag.all_ray_traced").register();
    public static final IntOption MOB_TORCHES = number("shadows.mob_torches", 24, 8, 1, 100, 1)
            .at(Pages.SHADOWS, "fine_tuning").cost(Cost.MEDIUM).enabledWhen(LightOptions::mobsByAnyLamp).register();
    public static final IntOption MOB_DISTANCE_TORCHES = IntOption.startingAt(
                    NamedStep.follow("litelights.option.shadows.mob_distance_torches.follow"), "shadows.mob_distance_torches", 8, 128, 8)
            .slowDefault(24).needsMod(RequiredMod.SODIUM)
            .at(Pages.SHADOWS, "fine_tuning").cost(Cost.MEDIUM).format(ValueFormat.BLOCKS)
            .enabledWhen(LightOptions::mobsByAnyLamp).register();
    public static final FloatOption SMALL_BRIGHTNESS = following("lights.small_brightness", 0.1F, 2.0F)
            .at(Pages.SHADOWS, "fine_tuning").enabledWhen(LightingPlan::smallGlow).register();

    // Surfaces

    public static final EnumOption<Shine> SHINE = choice("surfaces.shine", Shine.class, Shine.SIMPLE)
            .at(Pages.SURFACES, "shine").feature(SHINE_FEATURE).cost(Cost.LOW).choiceCost(Shine.OFF, Cost.FREE).choiceCost(Shine.FULL, Cost.MEDIUM).register();
    public static final FloatOption SHINE_STRENGTH = percent("surfaces.shine_strength", 0.0F, 2.0F, 0.05F)
            .at(Pages.SURFACES, "shine").enabledWhen(LightOptions::shines).register();
    public static final FloatOption METAL_STRENGTH = following("surfaces.metal_strength", 0.0F, 2.0F)
            .at(Pages.SURFACES, "shine").enabledWhen(LightOptions::shines).register();
    public static final FloatOption METAL_SHARPNESS = percent("surfaces.metal_sharpness", 0.25F, 4.0F, 0.25F)
            .at(Pages.SURFACES, "shine").enabledWhen(LightOptions::shines).register();
    public static final EnumOption<Relief> RELIEF = choice("surfaces.relief", Relief.class, Relief.OFF)
            .at(Pages.SURFACES, "relief").feature(RELIEF_FEATURE).cost(Cost.MEDIUM).choiceCost(Relief.OFF, Cost.FREE)
            .choiceCost(Relief.DEEP, Cost.HIGH).choiceCost(Relief.DEEP_SIDE_LIGHT, Cost.HIGH).register();
    /** Also that of bumps, which are lit from the side. Its id is from when it was that of depth as well. */
    public static final FloatOption SIDE_LIGHT_INTENSITY = percent("surfaces.relief_strength", 0.0F, 2.0F, 0.05F)
            .at(Pages.SURFACES, "relief").enabledWhen(values -> hasSideLight(values) || values.get(RELIEF) == Relief.BUMPS).register();
    public static final FloatOption RELIEF_SOFTNESS = percent("surfaces.relief_softness", 0.0F, 1.0F, 0.1F)
            .at(Pages.SURFACES, "relief").enabledWhen(LightOptions::hasSideLight).register();
    public static final FloatOption DEPTH_INTENSITY = percent("surfaces.depth_strength", 0.0F, 2.0F, 0.05F)
            .at(Pages.SURFACES, "relief").enabledWhen(LightOptions::hasDepth).register();
    public static final IntOption RELIEF_DISTANCE = IntOption.builder("surfaces.relief_distance", 22, 8, 48, 2)
            .followsDefault().needsMod(RequiredMod.SODIUM)
            .at(Pages.SURFACES, "relief").format(ValueFormat.BLOCKS)
            .enabledWhen(LightOptions::hasDepth).register();
    public static final BoolOption RELIEF_SHADOWS = onOff("surfaces.relief_shadows", true)
            .at(Pages.SURFACES, "relief").enabledWhen(LightOptions::hasDepth).register();
    public static final BoolOption RELIEF_EDGES = onOff("surfaces.relief_edges", false)
            .at(Pages.SURFACES, "relief").feature(RELIEF_EDGES_FEATURE).cost(Cost.MEDIUM).enabledWhen(LightOptions::hasDepth).register();
    /** Vibrancy's {@code SurfaceKind}, by the last part of the rows' ids. */
    static final List<String> SURFACE_KINDS = OldVibrancySetting.SURFACE_KINDS;
    static final List<FloatOption> RELIEF_OF_KINDS = SURFACE_KINDS.stream()
            .map(kind -> percent("surfaces.relief_of." + kind, 0.0F, 2.0F, 0.1F)
                    .at(Pages.SURFACES, "relief_more").enabledWhen(values -> values.get(RELIEF) != Relief.OFF).register()).toList();
    /** Only what reflects the sky and the sun goes by how rough a surface is. */
    static final List<FloatOption> ROUGHNESS_OF_KINDS = SURFACE_KINDS.stream()
            .map(kind -> percent("surfaces.roughness_of." + kind, 0.0F, 2.0F, 0.1F)
                    .at(Pages.SURFACES, "shine_more").enabledWhen(values -> values.get(SHINE) == Shine.FULL).register()).toList();

    // Dimensions

    /** While a Realtime sun draws the End's flash with shadows, the game's even one stays out. */
    public static final BoolOption REPLACE_END_FLASH = onOff("dimensions.end.replace_flash", true)
            .at(Pages.DIMENSIONS, "end").enabledWhen(LightingPlan::realtimeSun).register();

    /** Loads the class, which registers every option. */
    static void init() {
    }

    private static boolean tracedSun(OptionValues values) {
        return rayTraced(values) && values.get(TRACED_SUN) == TracedSun.RAY_TRACED;
    }

    private static boolean choosesLampsToTrace(OptionValues values) {
        return rayTraced(values) && !LightingPlan.tracesEverything(values);
    }

    private static boolean drawsLampMaps(OptionValues values) {
        return LightingPlan.anyLamp(values) && !LightingPlan.tracesEverything(values);
    }

    private static boolean rayTraced(OptionValues values) {
        return values.get(LiteLightsOptions.LIGHTING_MODE) == LightingMode.RAY_TRACED;
    }

    private static boolean heldLightsShadeMobs(OptionValues values) {
        return LightingPlan.torchShadows(values) && LightingPlan.mobsByTorches(values)
                && (values.on(DYNAMIC_SHADOWS) || values.on(DRAW_HELD_LIGHTS));
    }

    private static boolean anyLampOrGlow(OptionValues values) {
        return LightingPlan.anyLamp(values) || LightingPlan.smallGlow(values);
    }

    /** Whether anything casts shadows, so that the rows for all shadows matter. */
    static boolean anyShadow(OptionValues values) {
        return LightingPlan.anySun(values) || LightingPlan.anyLamp(values);
    }

    private static boolean mobsByAnyLamp(OptionValues values) {
        return LightingPlan.anyLamp(values) && LightingPlan.mobsByTorches(values);
    }

    private static boolean bounces(OptionValues values) {
        return values.get(BOUNCE) != BouncedLight.OFF;
    }

    private static boolean shines(OptionValues values) {
        return values.get(SHINE) != Shine.OFF;
    }

    static boolean hasSideLight(OptionValues values) {
        return values.get(RELIEF) == Relief.SIDE_LIGHT || values.get(RELIEF) == Relief.DEEP_SIDE_LIGHT;
    }

    private static boolean hasDepth(OptionValues values) {
        return values.get(RELIEF) == Relief.DEEP || values.get(RELIEF) == Relief.DEEP_SIDE_LIGHT;
    }

    // All of these are drawn through Sodium, and take a better default of a later version until the player picks a value.

    private static BoolOption.Builder onOff(String id, boolean defaultValue) {
        return BoolOption.builder(id, defaultValue).followsDefault().needsMod(RequiredMod.SODIUM);
    }

    private static <E extends Enum<E>> EnumOption.Builder<E> choice(String id, Class<E> type, E defaultValue) {
        return EnumOption.builder(id, type, defaultValue).followsDefault().needsMod(RequiredMod.SODIUM);
    }

    private static FloatOption.Builder percent(String id, float min, float max, float step) {
        return FloatOption.builder(id, 1.0F, min, max, step).followsDefault().needsMod(RequiredMod.SODIUM);
    }

    private static FloatOption.Builder following(String id, float min, float max) {
        return FloatOption.startingAt(NamedStep.follow("litelights.option." + id + ".follow"), id, min, max, 0.05F)
                .followsDefault().needsMod(RequiredMod.SODIUM);
    }

    private static IntOption.Builder number(String id, int defaultValue, int slowDefault, int min, int max, int step) {
        return IntOption.builder(id, defaultValue, min, max, step).slowDefault(slowDefault)
                .needsMod(RequiredMod.SODIUM);
    }
}
