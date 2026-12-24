package com.thenathe.litelights.config;

import com.google.gson.JsonObject;
import com.thenathe.litelights.config.LiteLightsOptions.AntiAliasing;
import com.thenathe.litelights.config.LiteLightsOptions.Clouds;
import com.thenathe.litelights.config.LiteLightsOptions.DistanceFill;
import com.thenathe.litelights.config.LiteLightsOptions.FarShadows;
import com.thenathe.litelights.config.LiteLightsOptions.GlassDetail;
import com.thenathe.litelights.config.LiteLightsOptions.JumpSplash;
import com.thenathe.litelights.config.LiteLightsOptions.LightModel;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MirrorDetail;
import com.thenathe.litelights.config.LiteLightsOptions.ParticleDensity;
import com.thenathe.litelights.config.LiteLightsOptions.PrecipitationLook;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowDetail;
import com.thenathe.litelights.config.LiteLightsOptions.SnowSandSprites;
import com.thenathe.litelights.config.LiteLightsOptions.SpawnDistance;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import com.thenathe.litelights.config.LiteLightsOptions.Upscaling;
import com.thenathe.litelights.config.LiteLightsOptions.WeatherDensity;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The first-time setup (defaults098): on a fresh install the title screen asks how powerful the
 * computer is, and each answer sets LiteLights' quality and distance settings to suit. The
 * creator's recommended keeps the defaults. Only options that cost frame time are in the presets;
 * looks (palettes, colours, strengths) stay as they are in every answer.
 *
 * <p>The question is asked once: when the game started without a settings file, and setup hasn't
 * been finished yet. Players of LiteLights already have a file, so they never see it and nothing of
 * theirs changes. The General page can open it again.
 *
 * <p>Players who have only used Vibrancy: Vulkanized are asked too, as LiteLights' effects are new to
 * them. Theirs is another first answer, {@link #chooseVibrancyOnly}, and no answer touches what came
 * from Vibrancy's file.
 */
public final class FirstSetup {
    /** The module in the settings file that remembers setup was finished. */
    static final String MODULE = "first_setup";

    public enum Tier { INTEGRATED, EVERYDAY, GAMING, TOP }

    /**
     * The second question (1.3.1): how edges are smoothed. Each answer is a combination of the
     * Anti-aliasing and Upscaling rows, never settings of its own. FSR 1 is a spatial upscaler that
     * doesn't smooth edges itself, so it comes with TAA under it at the render size, as AMD asks for
     * (FSR-DESIGN.md), or with the cheaper FXAA on the weakest computers; FSR 3 does its own
     * anti-aliasing and the Anti-aliasing row stands aside, kept as it is. FSR 3 is the creator's
     * recommended, except on the weakest computers ({@link #recommendedFor}).
     */
    public enum Smoothing {
        OFF, FXAA, TAA, FSR1, FSR3;

        /**
         * The answer to mark after this first answer, null for one that doesn't name a computer. FSR 3 takes so
         * long by itself that hardly any frames come back from it, where they do from FSR 1 (TIMINGS.md, under
         * Upscaling).
         */
        public static Smoothing recommendedFor(@Nullable Tier tier) {
            return tier == Tier.INTEGRATED ? FSR1 : FSR3;
        }

        public boolean upscales() {
            return this == FSR1 || this == FSR3;
        }

        /**
         * The render scales offered, in percent of the window per side: AMD's Performance, Balanced
         * and Quality points, and for FSR 3 also 100 %, where it anti-aliases without upscaling. FSR 1
         * at 100 % would only sharpen (WorldScale), so it isn't offered there.
         */
        public List<Integer> scales() {
            return switch (this) {
                case FSR1 -> List.of(50, 59, 67);
                case FSR3 -> List.of(50, 59, 67, 100);
                default -> List.of();
            };
        }
    }

    /** The render scale the smoothing question starts at: AMD's Quality point. */
    public static final int RECOMMENDED_SCALE = 67;

    /**
     * Each preset's values, one row per option, in the order of the answers: integrated graphics
     * or an old computer, a new non-gaming computer, an older or budget gaming computer, and a top
     * of the line gaming computer. The defaults sit between the middle two. The lowest answer
     * keeps every effect and only takes its cheapest setting. DECISIONS.md, under defaults098, has the
     * same table with the defaults beside it. Mist style, which every answer kept at Mist field, went
     * with the 3D puffs in 1.3.7.
     */
    static final List<Preset<?>> PRESETS = List.of(
        //     option                                       integrated / old            new non-gaming              older or budget gaming      top of the line
        preset(LiteLightsOptions.ANTI_ALIASING,             AntiAliasing.OFF,           AntiAliasing.OFF,           AntiAliasing.FXAA,          AntiAliasing.TAA),
        preset(LiteLightsOptions.LIGHTING_MODE,             LightingMode.LITE,          LightingMode.LITE,          LightingMode.LITE,          LightingMode.LITE),
        preset(LiteLightsOptions.LIGHT_MODEL,               LightModel.SHADOWS_ONLY,    LightModel.RELIT,           LightModel.RELIT,           LightModel.RELIT),
        preset(LiteLightsOptions.SHADOW_DETAIL,             ShadowDetail.FASTEST,       ShadowDetail.SHARP,         ShadowDetail.SHARPEST,      ShadowDetail.ULTRA),
        preset(LiteLightsOptions.SHADOW_REACH,              64,                         128,                        256,                        512),
        preset(LiteLightsOptions.FAR_SHADOWS,               FarShadows.SCREEN_SPACE,    FarShadows.SCREEN_SPACE,    FarShadows.ADVANCED,        FarShadows.ADVANCED),
        preset(LiteLightsOptions.CLOUDS,                    Clouds.FLAT,                Clouds.FLAT,                Clouds.FANCY,               Clouds.FANCY),
        preset(LiteLightsOptions.CLOUD_LAYERS,              1,                          1,                          2,                          2),
        preset(LiteLightsOptions.SUNBEAM_QUALITY,           SunbeamQuality.LOW,         SunbeamQuality.LOW,         SunbeamQuality.HIGH,        SunbeamQuality.ULTRA),
        preset(LiteLightsOptions.WATER_MIRRORS,             true,                       true,                       true,                       true),
        preset(LiteLightsOptions.MIRROR_DETAIL,             MirrorDetail.COARSE,        MirrorDetail.COARSE,        MirrorDetail.BALANCED,      MirrorDetail.FINE),
        preset(LiteLightsOptions.OCEAN_WAVES,               true,                       true,                       true,                       true),
        preset(LiteLightsOptions.UNDERWATER_BLUR,           false,                      false,                      false,                      true),
        preset(LiteLightsOptions.JUMP_SPLASH,               JumpSplash.BASIC,           JumpSplash.ADVANCED,        JumpSplash.ADVANCED,        JumpSplash.ADVANCED),
        preset(LiteLightsOptions.PARTICLE_DENSITY,          ParticleDensity.SPARSE,     ParticleDensity.SPARSE,     ParticleDensity.FULL,       ParticleDensity.FULL),
        preset(LiteLightsOptions.PARTICLE_DISTANCE,         SpawnDistance.NEAR,         SpawnDistance.NEAR,         SpawnDistance.MEDIUM,       SpawnDistance.VERY_FAR),
        preset(LiteLightsOptions.PARTICLE_DISTANCE_FILL,    DistanceFill.SPREAD,        DistanceFill.SPREAD,        DistanceFill.SPREAD,        DistanceFill.FILL),
        preset(LiteLightsOptions.SNOW_SAND_SPRITES,         SnowSandSprites.VANILLA,    SnowSandSprites.VANILLA,    SnowSandSprites.VANILLA,    SnowSandSprites.DETAILED),
        preset(LiteLightsOptions.PRECIPITATION,             PrecipitationLook.VANILLA_PLUS, PrecipitationLook.LITELIGHTS, PrecipitationLook.LITELIGHTS, PrecipitationLook.LITELIGHTS),
        preset(LiteLightsOptions.WEATHER_DENSITY,           WeatherDensity.LIGHT,       WeatherDensity.LIGHT,       WeatherDensity.MEDIUM,      WeatherDensity.DENSE),
        preset(LiteLightsOptions.WEATHER_DISTANCE,          SpawnDistance.NEAR,         SpawnDistance.NEAR,         SpawnDistance.MEDIUM,       SpawnDistance.VERY_FAR),
        preset(LiteLightsOptions.WEATHER_DISTANCE_FILL,     DistanceFill.SPREAD,        DistanceFill.SPREAD,        DistanceFill.SPREAD,        DistanceFill.FILL),
        preset(LiteLightsOptions.GLASS_DETAIL,              GlassDetail.TEXELS_16,      GlassDetail.TEXELS_16,      GlassDetail.TEXELS_16,      GlassDetail.TEXELS_32)
    );

    /**
     * Switches the creator's recommended also puts back to their defaults: effects that cost frame
     * time but have no lighter setting for the answers to step down to, so those leave them as they
     * are. On by default since 1.3.1 (defaults131), so a player who had them off before can have
     * the creator's look again from here. Far terrain's switch is its module's row, found by id; it
     * isn't there while far terrain steps aside for another mod.
     */
    static final List<String> RECOMMENDED_SWITCHES = List.of("weather.visual_snow", "far_terrain.enabled");

    /** Switches outside the pages that {@link #chooseVibrancyOnly} turns off as a whole. */
    private static final Set<String> LITELIGHTS_EFFECTS = Set.of("sky.falling_stars", "fog.mist_banks", "general.natural_foliage",
            "general.modded_biome_fog", "outlines.enabled", "far_terrain.enabled");

    record Preset<T>(Option<T> option, T integrated, T everyday, T gaming, T top) {
        T value(Tier tier) {
            return switch (tier) {
                case INTEGRATED -> integrated;
                case EVERYDAY -> everyday;
                case GAMING -> gaming;
                case TOP -> top;
            };
        }

        void apply(T value) {
            setAsTheScreenWould(option, value);
        }
    }

    /**
     * Sets the option as the settings screen would let a player: not while another mod handles it
     * or it isn't available (a missing far-terrain mod, Particle Rain's weather), and not to a
     * choice that can't be picked (TAA while it's failed).
     */
    static <T> void setAsTheScreenWould(Option<T> option, T value) {
        if (!option.state().editable()) {
            return;
        }
        if (option instanceof EnumOption<?> choice && !choiceEditable(choice, value)) {
            return;
        }
        option.set(value);
    }

    private static <E extends Enum<E>> boolean choiceEditable(EnumOption<E> option, Object value) {
        return option.choiceState(option.type().cast(value)).editable();
    }

    private static <T> Preset<T> preset(Option<T> option, T integrated, T everyday, T gaming, T top) {
        return new Preset<>(option, integrated, everyday, gaming, top);
    }

    private FirstSetup() {
    }

    /** Whether the title screen should ask: a fresh install that hasn't answered yet. */
    public static boolean due() {
        return due(LiteLightsConfig.file());
    }

    static boolean due(ConfigFile file) {
        return !done(file) && !file.besideLiteLightsFile() && (file.startedWithoutFile() || isWaiting(file));
    }

    /** Has the question asked at a later start as well, for a player whose first start already saved a file. */
    static void keepAsking(ConfigFile file) {
        file.module(MODULE).addProperty("waiting", true);
    }

    private static boolean isWaiting(ConfigFile file) {
        return file.hasModule(MODULE) && file.module(MODULE).has("waiting");
    }

    static boolean done(ConfigFile file) {
        return file.hasModule(MODULE) && file.module(MODULE).has("done") && file.module(MODULE).get("done").getAsBoolean();
    }

    /** Sets every option in the presets for this answer, then remembers setup as finished and saves. */
    public static void choose(Tier tier) {
        Set<String> kept = fromVibrancy();
        for (Preset<?> preset : PRESETS) {
            if (!kept.contains(preset.option().id())) {
                applyFor(preset, tier);
            }
        }
        finish();
    }

    /** Whether to offer {@link #chooseVibrancyOnly}, as the first and marked answer: the player has only used Vibrancy. */
    public static boolean offersVibrancyOnly() {
        return LiteLightsConfig.file().onlyFromVibrancy();
    }

    /**
     * The game as Vibrancy left it: LiteLights' own effects off or at the vanilla look. Lights, shadows and
     * the surface effects stay as they came from Vibrancy's file.
     */
    public static void chooseVibrancyOnly() {
        turnOffLiteLightsEffects();
        finish();
    }

    private static void turnOffLiteLightsEffects() {
        for (Option<?> option : LiteLightsConfig.registry().all()) {
            if (option instanceof BoolOption effect && isLiteLightsEffect(effect)) {
                setAsTheScreenWould(effect, false);
            }
        }
        setAsTheScreenWould(LiteLightsOptions.GRADE_SCHEDULE, LiteLightsOptions.GradeSchedule.OFF);
        setAsTheScreenWould(LiteLightsOptions.TONE_CURVE, LiteLightsOptions.ToneCurve.VANILLA_FRIENDLY);
        setAsTheScreenWould(LiteLightsOptions.SKY_PALETTE, LiteLightsOptions.SkyPalette.VANILLA_COLOURS);
        setAsTheScreenWould(LiteLightsOptions.CLOUDS, Clouds.FANCY);
        setAsTheScreenWould(LiteLightsOptions.FOG_LOOK, LiteLightsOptions.FogLook.VANILLA);
        setAsTheScreenWould(LiteLightsOptions.WATER_PALETTE, LiteLightsOptions.WaterPalette.VANILLA_COLOURS);
        setAsTheScreenWould(LiteLightsOptions.JUMP_SPLASH, JumpSplash.OFF);
        setAsTheScreenWould(LiteLightsOptions.PARTICLE_DENSITY, ParticleDensity.OFF);
        setAsTheScreenWould(LiteLightsOptions.PRECIPITATION, PrecipitationLook.VANILLA);
        setAsTheScreenWould(LiteLightsOptions.SNOWY_LEAVES, LiteLightsOptions.SnowyLeavesLook.OFF);
        // chosen, not only set: the row may still be waiting for its feature
        LiteLightsConfig.registry().choose(OptimizationOptions.LEAF_CULLING, OptimizationOptions.LeafCulling.NONE);
    }

    /** The switches {@link #chooseVibrancyOnly} turns off: whole pages, and the ones named here. */
    private static boolean isLiteLightsEffect(BoolOption option) {
        // the first came with Vibrancy, and the performance part changes no look
        if (option == LightOptions.REPLACE_END_FLASH || option.isOutside()) {
            return false;
        }
        return switch (option.page()) {
            case Pages.LIGHTING, Pages.WATER, Pages.VEGETATION, Pages.WEATHER, Pages.VISUAL_SNOW -> true;
            case Pages.DIMENSIONS -> option.section().equals("end") || option.section().equals("nether");
            default -> LITELIGHTS_EFFECTS.contains(option.id());
        };
    }

    /** Options no answer changes: those a player who has only used Vibrancy brought along. */
    private static Set<String> fromVibrancy() {
        return LiteLightsConfig.file().broughtFromVibrancy();
    }

    /**
     * The creator's recommended: the preset options back at their defaults. On a fresh install
     * that changes nothing; run again later, it undoes an earlier answer.
     */
    public static void useRecommended() {
        Set<String> kept = fromVibrancy();
        for (Preset<?> preset : PRESETS) {
            if (!kept.contains(preset.option().id())) {
                preset.option().reset();
            }
        }
        for (String id : RECOMMENDED_SWITCHES) {
            Option<?> option = LiteLightsConfig.registry().get(id);
            if (option != null) {
                option.reset();
            }
        }
        finish();
    }

    /** What smooths the edges before FSR 1 after this first answer, null for one that doesn't name a computer. */
    public static AntiAliasing underFsr1(@Nullable Tier tier) {
        return tier == Tier.INTEGRATED ? AntiAliasing.FXAA : AntiAliasing.TAA;
    }

    /**
     * The answer to the smoothing question: the Anti-aliasing and Upscaling rows, and the Render
     * scale for FSR (one of {@link Smoothing#scales()}), each set as the settings screen would let a
     * player; then saved. {@code tier} is the answer to the question before, see {@link #underFsr1}.
     */
    public static void chooseSmoothing(Smoothing smoothing, int scalePercent, @Nullable Tier tier) {
        if (smoothing.upscales() && !smoothing.scales().contains(scalePercent)) {
            throw new IllegalArgumentException(scalePercent + " % isn't a render scale offered with " + smoothing);
        }
        switch (smoothing) {
            case OFF -> smoothingRows(AntiAliasing.OFF, Upscaling.OFF);
            case FXAA -> smoothingRows(AntiAliasing.FXAA, Upscaling.OFF);
            case TAA -> smoothingRows(AntiAliasing.TAA, Upscaling.OFF);
            case FSR1 -> smoothingRows(underFsr1(tier), Upscaling.FSR1);
            case FSR3 -> smoothingRows(null, Upscaling.FSR3);
        }
        if (smoothing.upscales()) {
            setAsTheScreenWould(LiteLightsOptions.RENDER_SCALE, scalePercent);
        }
        LiteLightsConfig.save();
    }

    /** Anti-aliasing (left as it is when null) and Upscaling, each only where the screen would allow it. */
    private static void smoothingRows(AntiAliasing antiAliasing, Upscaling upscaling) {
        if (antiAliasing != null) {
            setAsTheScreenWould(LiteLightsOptions.ANTI_ALIASING, antiAliasing);
        }
        setAsTheScreenWould(LiteLightsOptions.UPSCALING, upscaling);
    }

    /**
     * Closed without an answer: the game keeps the look it had, and the question isn't asked again. For
     * a player of Vibrancy that takes turning LiteLights' effects off.
     */
    public static void dismiss() {
        if (offersVibrancyOnly() && !done(LiteLightsConfig.file())) {
            turnOffLiteLightsEffects();
        }
        finish();
    }

    private static <T> void applyFor(Preset<T> preset, Tier tier) {
        preset.apply(preset.value(tier));
    }

    private static void finish() {
        markDone(LiteLightsConfig.file());
        LiteLightsConfig.save();
    }

    static void markDone(ConfigFile file) {
        JsonObject module = file.module(MODULE);
        module.addProperty("done", true);
    }
}
