package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thenathe.litelights.api.LightSettings;
import com.thenathe.litelights.config.LightOptions.RaysPerShadow;
import com.thenathe.litelights.config.LightOptions.Relief;
import com.thenathe.litelights.config.LightOptions.RoundShadows;
import com.thenathe.litelights.config.LightOptions.Shine;
import com.thenathe.litelights.config.LightOptions.TracedSun;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowDetail;
import com.thenathe.litelights.gui.SettingsScreen;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * The unified settings as Vibrancy's old switches, both ways: its renderer reads them from here, and its
 * own screen and tests change them here. What the combined choices come to is {@link LightingPlan}'s.
 *
 * <p>An id without an entry below isn't lost: its value is kept in the settings file under
 * {@code modules.vibrancy} until it gets one. How to add an entry is in docs/SETTINGS-API.md.
 */
public final class VibrancySwitches implements LightSettings {
    /** The module in the settings file with values of ids that have no row yet. */
    static final String MODULE = "vibrancy";

    /** @param change takes the new value, or null for the default */
    private record Entry(Function<OptionValues, JsonPrimitive> read, Consumer<@Nullable JsonPrimitive> change) {
    }

    /** Rows that can be used once Vibrancy reads all of these. */
    private static final Map<Option<?>, List<String>> READY_WITH = Map.of(
            LightOptions.BOUNCE_RAYS, List.of("lighting.bounce_rays"),
            LightOptions.BOUNCES, List.of("lighting.bounces"),
            LightOptions.MOBS_TRACED, List.of("rayTracing.entityShadowMethod"),
            LightOptions.RAYS, List.of("shadows.rays"),
            LightOptions.LIGHT_SIZE, List.of("shadows.light_size"),
            LightOptions.DYNAMIC_SHADOWS, List.of("lights.dynamic_shadows"),
            LightOptions.DRAW_HELD_LIGHTS, List.of("lights.draw_held"),
            LightOptions.HIDE_OWN_SHADOW, List.of("lights.hide_own_shadow"));

    private final OptionRegistry registry;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private boolean isChanging;

    public VibrancySwitches() {
        LiteLightsConfig.init();
        registry = LiteLightsConfig.registry();
        SettingsMerge.COPIED.forEach((oldId, id) -> copied(oldId, registry.get(id)));
        copied("general.modEnabled", LightOptions.ADDED_LIGHTS);
        copied("lights.together", LightOptions.TOGETHER);
        lightingMode();
        mobs();
        surfaces();
        bouncedLight();
        softShadows();
        heldLights();
        copied("lights.skip_hidden", LightOptions.SKIP_HIDDEN);
        copied("shadows.sun_rays_at_edges", LightOptions.SUN_RAYS_AT_EDGES);
        entry("shadows.sun_traced_everywhere", values -> onOff(LightingPlan.tracesEverything(values)), VibrancySwitches::traceEverything);
        // The four pixels of a square share their rays for either of the two blurs. Vibrancy still calls that what the row was called
        // that had it alone, and whoever switches it there switches the first of them.
        entries.put("shadows.smooth_rays", new Entry(values -> onOff(LiteLightsOptions.softShadowEdges(values)),
                value -> registry.chooseStored(LiteLightsOptions.SOFTEN_SHADOW_EDGES, value)));
        followers();
        registry.addListener(option -> changed());
    }

    @Override
    public @Nullable JsonElement value(String id) {
        Entry entry = entries.get(id);
        return entry == null ? LiteLightsConfig.module(MODULE).get(id) : entry.read().apply(OptionValues.LIVE);
    }

    @Override
    public @Nullable JsonElement defaultValue(String id) {
        Entry entry = entries.get(id);
        return entry == null ? null : entry.read().apply(OptionValues.DEFAULTS);
    }

    @Override
    public SharedShadows sharedShadows() {
        return new SharedShadows(LiteLightsOptions.SHADOW_DARKNESS.get(), LiteLightsOptions.SUN_BRIGHTNESS.get(),
                ShadowReach.ofMap(OptionValues.LIVE), LiteLightsOptions.SUNLIGHT_COLOUR.get(),
                LightingPlan.mobsInSun(OptionValues.LIVE), LightingPlan.mobsByTorches(OptionValues.LIVE));
    }

    @Override
    public void change(Map<String, @Nullable JsonElement> changes) {
        isChanging = true;
        try {
            // in the order of the entries, which has rows that follow another one after it
            entries.forEach((id, entry) -> {
                if (changes.containsKey(id)) {
                    entry.change().accept(OldVibrancySetting.of(id).read(changes.get(id)));
                }
            });
            JsonObject others = LiteLightsConfig.module(MODULE);
            changes.forEach((id, value) -> {
                if (!entries.containsKey(id)) {
                    OldSettings.Json.put(others, id, value);
                }
            });
        } finally {
            isChanging = false;
        }
        changed();
        LiteLightsConfig.save();
    }

    @Override
    public Screen screen(@Nullable Screen parent) {
        return SettingsScreen.create(parent, Pages.SHADOWS);
    }

    @Override
    public void onChange(Runnable listener) {
        listeners.add(listener);
    }

    private void changed() {
        if (!isChanging) {
            listeners.forEach(Runnable::run);
        }
    }

    @Override
    public void report(Part part, Supplier<PartState> state) {
        String feature = switch (part) {
            case RAY_TRACING -> LightOptions.RAY_TRACING_FEATURE;
            case RAY_TRACED_SUN -> LightOptions.TRACED_SUN_FEATURE;
            case RAY_TRACED_MOBS -> LightOptions.TRACED_MOBS_FEATURE;
            case BOUNCED_LIGHT -> LightOptions.BOUNCED_LIGHT_FEATURE;
            case RAY_TRACED_BOUNCED_LIGHT -> LightOptions.TRACED_BOUNCES_FEATURE;
            case SMOOTH_LIGHT -> LightOptions.SMOOTH_LIGHT_FEATURE;
            case HELD_LIGHTS -> LightOptions.HELD_LIGHTS_FEATURE;
            case SHINE -> LightOptions.SHINE_FEATURE;
            case RELIEF -> LightOptions.RELIEF_FEATURE;
            case RELIEF_EDGES -> LightOptions.RELIEF_EDGES_FEATURE;
        };
        Feature.of(feature).stateFrom(() -> switch (state.get()) {
            case PartState.Ready ignored -> RowState.READY;
            case PartState.Unavailable unavailable -> new RowState.Unavailable(unavailable.reason());
            case PartState.NotWorking waiting -> new RowState.NotWorking(waiting.reason());
            case PartState.RestartNeeded restart -> new RowState.RestartNeeded(restart.text());
            case PartState.Failed failed -> new RowState.Failed(failed.reason(), failed.retry());
        });
    }

    @Override
    public void cannotRun(String reason) {
        RequiredMod.SODIUM.markUnusable(reason);
        changed();
    }

    @Override
    public void reads(Collection<String> ids) {
        READY_WITH.forEach((option, needed) -> {
            if (ids.containsAll(needed)) {
                option.markBuilt();
            }
        });
    }

    @Override
    public void built(String rowId) {
        Option<?> option = registry.get(rowId);
        if (option == null) {
            throw new IllegalArgumentException("There is no setting " + rowId);
        }
        option.markBuilt();
    }

    private void lightingMode() {
        entries.put("skyLights.enabled", new Entry(values -> onOff(LightingPlan.realtimeSun(values)), value -> {
            // without the light it adds, the sun still has shadows
            light(LightingPlan.anySun(OptionValues.LIVE), value != null && value.getAsBoolean(), isRayTraced());
            if (value == null) {
                afterReset();
            }
        }));
        entries.put("rayTracing.enabled", new Entry(values -> onOff(LightingPlan.mode(values) == LightingMode.RAY_TRACED), value -> {
            light(LightingPlan.liteSun(OptionValues.LIVE), LightingPlan.realtimeSun(OptionValues.LIVE), value != null && value.getAsBoolean());
            if (value == null) {
                afterReset();
            }
        }));
        entries.put("blockLights.raytraced.enabled", new Entry(values -> onOff(LightingPlan.torchShadows(values)),
                value -> registry.chooseStored(LightOptions.TORCH_SHADOWS, value)));
        entries.put("skyLights.resolution", new Entry(values -> new JsonPrimitive(LightingPlan.sunMapSize(values)), value -> {
            if (value == null) {
                LiteLightsOptions.SHADOW_DETAIL.reset();
                return;
            }
            ShadowDetail detail = LightingPlan.detailFor(value.getAsInt());
            if (detail == ShadowDetail.CUSTOM) {
                LiteLightsOptions.SHADOW_CUSTOM_SIZE.set(value.getAsInt());
            }
            LiteLightsOptions.SHADOW_DETAIL.set(detail);
        }));
        entries.put("appearance.vanillaLight", new Entry(
                values -> new JsonPrimitive(values.on(LightOptions.SMOOTH_LIGHT) ? "smooth" : "unchanged"),
                value -> registry.chooseStored(LightOptions.SMOOTH_LIGHT, value == null ? null : onOff(value.getAsString().equals("smooth")))));
    }

    /** Both switches are off by default, and with neither of them on the default is Lite, not no shadows at all. */
    private static void afterReset() {
        if (isRayTraced()) {
            return;
        }
        LightOptions.TRACED_SUN.reset();
        if (!LightingPlan.realtimeSun(OptionValues.LIVE)) {
            LiteLightsOptions.LIGHTING_MODE.reset();
        }
    }

    private static boolean isRayTraced() {
        return LightingPlan.mode(OptionValues.LIVE) == LightingMode.RAY_TRACED;
    }

    private void light(boolean liteSun, boolean realtimeSun, boolean rayTracing) {
        LightingPlan.Choices choices = LightingPlan.choicesFor(liteSun, realtimeSun, rayTracing);
        LiteLightsOptions.LIGHTING_MODE.set(choices.mode());
        // Rays are a Realtime sun to these switches, which have nothing to say about how it gets its shadows.
        boolean keepsRays = choices.tracedSun() == TracedSun.REALTIME && LightOptions.TRACED_SUN.get() == TracedSun.RAY_TRACED;
        if (rayTracing && !keepsRays) {
            registry.choose(LightOptions.TRACED_SUN, choices.tracedSun());
        }
    }

    private void mobs() {
        entry("entityShadows.enabled",
                values -> onOff(LightingPlan.mobsByTorches(values) || LightingPlan.mobsInSun(values) && LightingPlan.realtimeSun(values)),
                isOn -> {
                    boolean inSun = LightingPlan.realtimeSun(OptionValues.LIVE) ? isOn : LightingPlan.mobsInSun(OptionValues.LIVE);
                    LiteLightsOptions.MOB_SHADOWS.set(LightingPlan.mobShadows(inSun, isOn));
                });
        entries.put("entityShadows.hideVanillaShadows", new Entry(
                values -> onOff(values.get(LightOptions.ROUND_SHADOWS) != RoundShadows.KEEP), value -> {
                    if (value == null) {
                        LightOptions.ROUND_SHADOWS.reset();
                    } else if (!value.getAsBoolean()) {
                        registry.choose(LightOptions.ROUND_SHADOWS, RoundShadows.KEEP);
                    } else if (LightOptions.ROUND_SHADOWS.get() == RoundShadows.KEEP) {
                        registry.choose(LightOptions.ROUND_SHADOWS, RoundShadows.HIDE_WHERE_REAL);
                    }
                }));
    }

    private void surfaces() {
        entry("specularReflections.enabled", VibrancySwitches::shinesOnMetal, isOn -> shine(isFull(), isOn));
        entry("fauxPbr.enabled", values -> onOff(values.get(LightOptions.SHINE) == Shine.FULL),
                isOn -> shine(isOn, shinesOnMetal(OptionValues.LIVE).getAsBoolean()));
        entries.put("fauxPbr.strength", new Entry(values -> new JsonPrimitive(values.get(LightOptions.SHINE_STRENGTH)),
                value -> registry.chooseStored(LightOptions.SHINE_STRENGTH, value)));
        entry("rakingLight.enabled", values -> onOff(LightOptions.hasSideLight(values)),
                isOn -> relief(isOn, isOn && depthOf(OptionValues.LIVE).equals("bumps") ? "off" : depthOf(OptionValues.LIVE)));
        copied("rakingLight.softness", LightOptions.RELIEF_SOFTNESS);
        entries.put("surfaceDepth.mode", new Entry(values -> new JsonPrimitive(depthOf(values)),
                value -> relief(LightOptions.hasSideLight(OptionValues.LIVE), value == null ? "off" : value.getAsString())));
        copied("surfaceDepth.strength", LightOptions.DEPTH_INTENSITY);
        copied("surfaceDepth.distance", LightOptions.RELIEF_DISTANCE);
        copied("surfaceDepth.shadows", LightOptions.RELIEF_SHADOWS);
        copied("surfaces.relief_edges", LightOptions.RELIEF_EDGES);
        LightOptions.RELIEF_OF_KINDS.forEach(option -> copied(option.id(), option));
        LightOptions.ROUGHNESS_OF_KINDS.forEach(option -> copied(option.id(), option));
    }

    private static String depthOf(OptionValues values) {
        return switch (values.get(LightOptions.RELIEF)) {
            case OFF, SIDE_LIGHT -> "off";
            case BUMPS -> "bumps";
            case DEEP, DEEP_SIDE_LIGHT -> "parallax";
        };
    }

    /** Bumps are lit from the side already, so they are never together with side light. */
    private void relief(boolean sideLight, String depth) {
        registry.choose(LightOptions.RELIEF, switch (depth) {
            case "bumps" -> Relief.BUMPS;
            case "parallax" -> sideLight ? Relief.DEEP_SIDE_LIGHT : Relief.DEEP;
            default -> sideLight ? Relief.SIDE_LIGHT : Relief.OFF;
        });
    }

    private static boolean isFull() {
        return LightOptions.SHINE.get() == Shine.FULL;
    }

    private static JsonPrimitive shinesOnMetal(OptionValues values) {
        return onOff(values.get(LightOptions.SHINE) != Shine.OFF && values.get(LightOptions.METAL_STRENGTH) != 0.0F);
    }

    /** Full shine without any on metal is a strength of 0 there. */
    private void shine(boolean full, boolean onMetal) {
        registry.choose(LightOptions.SHINE, full ? Shine.FULL : onMetal ? Shine.SIMPLE : Shine.OFF);
        if (full && !onMetal) {
            registry.choose(LightOptions.METAL_STRENGTH, 0.0F);
        } else if (onMetal && LightOptions.METAL_STRENGTH.get() == 0.0F) {
            LightOptions.METAL_STRENGTH.reset();
        }
    }

    /** Rows with the ids they have here. Vibrancy's number for automatic bounces is 0. */
    private void bouncedLight() {
        copied("lighting.bounce_rays", LightOptions.BOUNCE_RAYS);
        entries.put("lighting.bounces", new Entry(values -> {
            int bounces = values.get(LightOptions.BOUNCES);
            return new JsonPrimitive(LightOptions.BOUNCES.isNamed(bounces) ? 0 : bounces);
        }, value -> registry.chooseStored(LightOptions.BOUNCES, value == null || value.getAsInt() == 0 ? null : value)));
    }

    /** Only means something to a ray traced sun, so this turns that on as well. */
    private static void traceEverything(boolean isOn) {
        if (isOn) {
            LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
            LightOptions.TRACED_SUN.set(LightOptions.TracedSun.RAY_TRACED);
        }
        LightOptions.SUN_TRACED_EVERYWHERE.set(isOn);
    }

    /** Vibrancy counts rays, where the row has a choice for each number. */
    private void softShadows() {
        entries.put("shadows.rays", new Entry(values -> new JsonPrimitive(values.get(LightOptions.RAYS).count()), value -> {
            if (value == null) {
                LightOptions.RAYS.reset();
            } else {
                registry.choose(LightOptions.RAYS, RaysPerShadow.closestTo(value.getAsInt()));
            }
        }));
        copied("shadows.light_size", LightOptions.LIGHT_SIZE);
    }

    private void heldLights() {
        copied("lights.dynamic_shadows", LightOptions.DYNAMIC_SHADOWS);
        copied("lights.draw_held", LightOptions.DRAW_HELD_LIGHTS);
        copied("lights.hide_own_shadow", LightOptions.HIDE_OWN_SHADOW);
    }

    /** Rows that take another one's value. Setting them to the same value has them follow it again. */
    private void followers() {
        entries.put("entityShadows.distance", new Entry(values -> new JsonPrimitive(LightingPlan.torchMobDistance(values)),
                value -> follow(LightOptions.MOB_DISTANCE_TORCHES, value,
                        value != null && value.getAsInt() == LightingPlan.halfDistance(LightOptions.MOB_DISTANCE.get()))));
        entries.put("blockLights.subtle.brightness", new Entry(values -> new JsonPrimitive(LightingPlan.smallLightBrightness(values)),
                value -> follow(LightOptions.SMALL_BRIGHTNESS, value,
                        value != null && value.getAsFloat() == LightOptions.BRIGHTNESS.get())));
        entries.put("specularReflections.strength", new Entry(values -> new JsonPrimitive(LightingPlan.metalStrength(values)),
                value -> follow(LightOptions.METAL_STRENGTH, value,
                        value != null && value.getAsFloat() == LightOptions.SHINE_STRENGTH.get())));
    }

    private void follow(Option<?> option, @Nullable JsonPrimitive value, boolean isSame) {
        registry.chooseStored(option, isSame ? new JsonPrimitive("follow") : value);
    }

    private void copied(String oldId, Option<?> option) {
        entries.put(oldId, new Entry(values -> written(option, values), value -> registry.chooseStored(option, value)));
    }

    private static <T> JsonPrimitive written(Option<T> option, OptionValues values) {
        return option.write(option.effective(values)).getAsJsonPrimitive();
    }

    /** A switch that is one side of a choice. Its default is what the choices' defaults come to. */
    private void entry(String id, Function<OptionValues, JsonPrimitive> read, Consumer<Boolean> change) {
        entries.put(id, new Entry(read,
                value -> change.accept((value != null ? value : read.apply(OptionValues.DEFAULTS)).getAsBoolean())));
    }

    private static JsonPrimitive onOff(boolean isOn) {
        return new JsonPrimitive(isOn);
    }
}
