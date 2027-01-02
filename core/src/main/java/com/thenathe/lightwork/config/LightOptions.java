package com.thenathe.lightwork.config;

import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import java.util.List;

/**
 * The settings of lamps, the Realtime and Ray Traced sun, bounced light and surfaces, which came with
 * Vibrancy: Vulkanized, and the rows that only exist since the two mods' settings are one list. The
 * choices both drive, {@link LightworkOptions#LIGHTING_MODE} and {@link LightworkOptions#MOB_SHADOWS},
 * are with the shadows in {@link LightworkOptions}. What they come to is in {@link LightingPlan}, and
 * {@link LightingSwitches} hands it to the lighting module's renderer under its old names.
 *
 * <p>{@link SettingsLayout} says where the rows are. How to add one is in docs/SETTINGS-API.md.
 */
public final class LightOptions {
    /** The state of these is reported by the lighting module's renderer (LightingSwitches). */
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
    public enum TracedSun { REALTIME, GRID, OFF, RAY_TRACED }

    public enum BouncedLight { OFF, ON, RAY_TRACED }

    /** What happens to the game's own round shadow below a mob. */
    public enum RoundShadows { HIDE_WHERE_REAL, ALWAYS_HIDE, KEEP }

    /** Simple: highlights of lamps on metal and shiny blocks. Full: also reflections of all lights and the sky at shallow angles. */
    public enum Shine { OFF, SIMPLE, FULL }

    /** How textures get their relief: from light coming from the side, from bumps, or with real depth, alone or with side light. */
    public enum Relief { OFF, SIDE_LIGHT, BUMPS, DEEP, DEEP_SIDE_LIGHT }

    // General

    /** The lighting module's switch for all it draws. Lightwork has none, so a switch for the whole mod is still to come. */
    public static final BoolOption ADDED_LIGHTS = onOff("general.enabled", true).at(Pages.GENERAL, "everything").register();

    // Light and shadows

    public static final EnumOption<TracedSun> TRACED_SUN = choice("lighting.traced_sun", TracedSun.class, TracedSun.REALTIME)
            .at(Pages.SHADOWS, "light_and_shadows").cost(Cost.HIGH)
            .choiceCost(TracedSun.OFF, Cost.FREE).choiceFeature(TracedSun.GRID, "shadows")
            .choiceFeature(TracedSun.RAY_TRACED, TRACED_SUN_FEATURE)
            .formerChoice("lite", TracedSun.GRID)
            .enabledWhen(LightOptions::rayTraced).register();
    public static final BoolOption TORCH_SHADOWS = onOff("lights.torch_shadows", true)
            .at(Pages.SHADOWS, "light_and_shadows").cost(Cost.HIGH)
            .forcedWhen(LightOptions::rayTraced, true, "lightwork.tag.always_with_ray_traced").register();
    public static final BoolOption DYNAMIC_SHADOWS = onOff("lights.dynamic_shadows", true)
            .at(Pages.SHADOWS, "light_and_shadows").cost(Cost.MEDIUM)
            .needsMod(RequiredMod.LAMB_DYNAMIC_LIGHTS).enabledWhen(LightingPlan::torchShadows).notBuilt().register();
    /** Has the lighting module draw the lights itself. LambDynamicLights only says what glows, once the player has switched its lights off. */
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
                    new NamedStep("automatic", "lightwork.option.lighting.bounces.automatic"), "lighting.bounces", 1, 6, 1)
            .followsDefault().needsMod(RequiredMod.SODIUM)
            .at(Pages.SHADOWS, "bounced_light").feature(BOUNCED_LIGHT_FEATURE).enabledWhen(LightOptions::bounces)
            .lowestLabel(LightDetails::automaticBounces).detail(LightDetails::bounces).setOnRelease().notBuilt().register();

    // Mobs

    /** How far from the camera mobs have a box in the block grid, which is what casts their shadows from every light. */
    public static final IntOption MOB_DISTANCE = IntOption.builder("shadows.mob_distance", 128, 8, 192, 8).slowDefault(64)
            .at(Pages.SHADOWS, "mobs").cost(Cost.MEDIUM).format(ValueFormat.BLOCKS)
            .enabledWhen(values -> anyShadow(values) && values.get(LightworkOptions.MOB_SHADOWS) != LightworkOptions.MobShadows.OFF)
            .register();
    public static final EnumOption<RoundShadows> ROUND_SHADOWS = EnumOption.builder("shadows.round", RoundShadows.class,
                    RoundShadows.HIDE_WHERE_REAL)
            .followsDefault().at(Pages.SHADOWS, "mobs")
            .enabledWhen(LightOptions::anyShadow).register();
    public static final BoolOption SUNLIGHT_ON_MOBS = onOff("lights.sunlight_on_mobs", true)
            .at(Pages.SHADOWS, "mobs").cost(Cost.LOW).enabledWhen(LightingPlan::realtimeSun).register();
    public static final BoolOption EVEN_MOB_SHADING = onOff("lights.even_mob_shading", false)
            .at(Pages.SHADOWS, "mobs").register();

    // Ray traced shadows: what hardware rays still do for shadows, now that a ray through the block grid can answer for all of them

    /** Grid rays answer for every shadow in Ray Traced as they do in the other modes, and mobs cast those of their boxes. */
    public static final BoolOption GRID_ONLY = onOff("shadows.grid_only", false)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.LOW).enabledWhen(LightOptions::rayTraced).register();
    /** A grid ray first, and a hardware ray only where the box of a mob is in its way, for the mob's own shape. */
    public static final BoolOption GRID_FIRST = onOff("shadows.grid_first", true)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.LOW).enabledWhen(LightOptions::tracesShadows)
            .lockedTag("lightwork.tag.grid_rays_only").register();
    /** Hardware rays near the camera and grid rays for what lies further away. Off sends hardware rays as far as shadows reach. */
    public static final BoolOption GRID_BEYOND_RAYS = onOff("shadows.grid_beyond_rays", true)
            .at(Pages.SHADOWS, "ray_traced").feature(TRACED_SUN_FEATURE).cost(Cost.HIGH)
            .enabledWhen(values -> tracesShadows(values) && !values.on(GRID_FIRST))
            .lockedTag("lightwork.tag.hardware_rays_everywhere_only").register();
    /** The lamps' rays of Ray Traced go out in the pass that Grid sends its own in, and the torch rows hold for them. Off, whatever is drawn sends them. */
    public static final BoolOption FAST_TRACED_TORCHES = onOff("shadows.fast_traced_torches", true)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.LOW).enabledWhen(LightOptions::tracesShadows)
            .lockedTag("lightwork.tag.grid_rays_only").register();
    public static final IntOption TRACED_MOST = number("shadows.traced_most", 32, 8, 8, 400, 8)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.HIGH).enabledWhen(LightOptions::choosesLampsToTrace)
            .lockedTagWhen(LightingPlan::tracesEverything, "lightwork.tag.all_ray_traced").register();
    public static final IntOption TRACED_DISTANCE = number("shadows.traced_distance", 48, 24, 8, 256, 8)
            .at(Pages.SHADOWS, "ray_traced").feature(RAY_TRACING_FEATURE).cost(Cost.HIGH).format(ValueFormat.BLOCKS)
            .enabledWhen(LightOptions::choosesLampsToTrace)
            .lockedTagWhen(LightingPlan::tracesEverything, "lightwork.tag.all_ray_traced").register();

    // Fine tuning

    public static final IntOption MOST_LIGHTS = number("lights.most", 400, 200, 25, 1000, 25)
            .at(Pages.SHADOWS, "fine_tuning").cost(Cost.HIGH).enabledWhen(LightingPlan::anyLamp).register();
    // lights.skip_hidden ("Skip hidden light") and lights.together ("Light everything in one go") were rows here. Both
    // are always on now: a file keeps what it says of them, and nothing reads it.
    public static final FloatOption SMALL_BRIGHTNESS = following("lights.small_brightness", 0.1F, 2.0F)
            .at(Pages.SHADOWS, "fine_tuning").enabledWhen(LightingPlan::smallGlow).register();

    // Which lights cast shadows: those that the player decides about, all others go by the lighting module's LightShadowRule

    static final List<BoolOption> CASTING_LIGHTS = OldLightingSetting.CASTING_LIGHTS.entrySet().stream()
            .map(light -> onOff("lights.casts." + light.getKey(), light.getValue())
                    .at(Pages.SHADOWS, "casting_lights").cost(Cost.MEDIUM).enabledWhen(LightingPlan::torchShadows).register()).toList();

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
    /** The lighting module's {@code SurfaceKind}, by the last part of the rows' ids. */
    static final List<String> SURFACE_KINDS = OldLightingSetting.SURFACE_KINDS;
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

    /** Whether hardware rays have any part in shadows. */
    public static boolean tracesShadows(OptionValues values) {
        return rayTraced(values) && !values.on(GRID_ONLY);
    }

    private static boolean choosesLampsToTrace(OptionValues values) {
        return tracesShadows(values) && !LightingPlan.tracesEverything(values);
    }

    private static boolean rayTraced(OptionValues values) {
        return values.get(LightworkOptions.LIGHTING_MODE) == LightingMode.RAY_TRACED;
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
        return FloatOption.startingAt(NamedStep.follow("lightwork.option." + id + ".follow"), id, min, max, 0.05F)
                .followsDefault().needsMod(RequiredMod.SODIUM);
    }

    private static IntOption.Builder number(String id, int defaultValue, int slowDefault, int min, int max, int step) {
        return IntOption.builder(id, defaultValue, min, max, step).slowDefault(slowDefault)
                .needsMod(RequiredMod.SODIUM);
    }
}
