package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thenathe.litelights.config.LightOptions.Relief;
import com.thenathe.litelights.config.LightOptions.RoundShadows;
import com.thenathe.litelights.config.LightOptions.Shine;
import com.thenathe.litelights.config.LiteLightsOptions.Automatic;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowDetail;
import com.thenathe.litelights.config.OldSettings.Json;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Turns the saved settings of LiteLights and Vibrancy: Vulkanized into those of the one list that
 * replaced both. It only looks at the two files' content, so the same files always give the same
 * result, which {@link OldSettings} uses to tell what has changed in them. It names options by id only:
 * it runs as the registry is made, before there are any.
 *
 * <p>LiteLights' values carry over under the ids they had, except for those that became part of a
 * choice. Vibrancy's file has only values the player picked; most are copied to the row that replaced
 * them ({@link #COPIED}), and the methods below do the rest. Where the two files disagree about a row
 * that both now share, the part that was drawing wins, and where both were, the one that shows more.
 */
final class SettingsMerge {
    /**
     * @param options       the unified settings by id, those that keep their default left out
     * @param modDefaults   LiteLights' "installed_mod_defaults"
     * @param modules       LiteLights' "modules"
     * @param rest          whatever else LiteLights' file had
     * @param formerVibrancy with Vibrancy's effects imported as off, what their rows would be with them on
     * @param disagreements a line for the log for every setting the files disagree about
     */
    record Result(JsonObject options, JsonObject modDefaults, JsonObject modules, JsonObject rest, JsonObject formerVibrancy,
                  List<String> disagreements, List<String> notUnderstoodLiteLights, List<String> notUnderstoodVibrancy) {
        private Result() {
            this(new JsonObject(), new JsonObject(), new JsonObject(), new JsonObject(), new JsonObject(),
                    new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        }
    }

    /** Rows Vibrancy had as they are now, by their old id. */
    static final Map<String, String> COPIED = Map.ofEntries(
            Map.entry("general.translucentLight", "lights.on_water_and_glass"),
            Map.entry("general.flickerStrength", "lights.flicker"),
            Map.entry("appearance.removeFaceShading", "lights.even_mob_shading"),
            Map.entry("appearance.hideEndFlash", "dimensions.end.replace_flash"),
            Map.entry("globalIllumination.mode", "lighting.bounce"),
            Map.entry("globalIllumination.strength", "lighting.bounce_strength"),
            Map.entry("rakingLight.strength", "surfaces.relief_strength"),
            Map.entry("blockLights.raytraced.enabled", "lights.torch_shadows"),
            Map.entry("blockLights.raytraced.brightness", "lights.brightness"),
            Map.entry("blockLights.raytraced.maxRendered", "lights.most"),
            Map.entry("blockLights.raytraced.updatesPerFrame", "lights.redraws"),
            Map.entry("blockLights.raytraced.animatedUpdatesPerFrame", "lights.moving_redraws"),
            Map.entry("blockLights.subtle.enabled", "lights.small_glow"),
            Map.entry("specularReflections.exponent", "surfaces.metal_sharpness"),
            Map.entry("skyLights.brightness", "lights.sunlight_brightness"),
            Map.entry("skyLights.translucentEnabled", "lights.coloured_sunlight"),
            Map.entry("skyLights.onEntities", "lights.sunlight_on_mobs"),
            Map.entry("skyLights.entityShadowDistance", "shadows.mob_distance"),
            Map.entry("entityShadows.blockEntityShadows", "shadows.chests"),
            Map.entry("entityShadows.maxLights", "shadows.mob_torches"),
            Map.entry("rayTracing.maxLights", "shadows.traced_most"),
            Map.entry("rayTracing.distance", "shadows.traced_distance"),
            Map.entry("rayTracing.onlyShadowEdges", "shadows.rays_at_edges"),
            Map.entry("rayTracing.entityShadowMethod", "shadows.mobs_traced"));

    static final String OLD_WORLD_SHADOWS = "shadows.world_shadows";
    static final String OLD_ENTITY_SHADOWS = "shadows.entities";
    /** How far Vibrancy's sky light cast shadows, which it had no setting for. */
    private static final int VIBRANCY_REACH = 256;
    // LiteLights' defaults, for entries its file doesn't have
    private static final int LITELIGHTS_REACH = 192;
    private static final ShadowDetail LITELIGHTS_DETAIL = ShadowDetail.SHARPEST;
    private static final int LITELIGHTS_CUSTOM_SIZE = 6144;

    /** What Vibrancy's effects are while its own switch, Mod Enabled, was off. */
    private static final Map<String, JsonPrimitive> EFFECTS_OFF = Map.of(
            "skyLights.enabled", new JsonPrimitive(false),
            "rayTracing.enabled", new JsonPrimitive(false),
            "blockLights.raytraced.enabled", new JsonPrimitive(false),
            "blockLights.subtle.enabled", new JsonPrimitive(false),
            "specularReflections.enabled", new JsonPrimitive(false),
            "fauxPbr.enabled", new JsonPrimitive(false),
            "rakingLight.enabled", new JsonPrimitive(false),
            "globalIllumination.mode", new JsonPrimitive("off"),
            "appearance.vanillaLight", new JsonPrimitive("unchanged"),
            "appearance.removeFaceShading", new JsonPrimitive(false));

    private final @Nullable JsonObject liteLights;
    private final VibrancyValues vibrancy;
    private final Result result = new Result();

    private SettingsMerge(@Nullable JsonObject liteLights, VibrancyValues vibrancy) {
        this.liteLights = liteLights;
        this.vibrancy = vibrancy;
    }

    /**
     * @param liteLights LiteLights' file at its last schema, or null without one
     * @param vibrancy   Vibrancy's file, or null without one
     * @param slowDevice whether the graphics device is one that Vibrancy had other defaults for
     */
    static Result merge(@Nullable JsonObject liteLights, @Nullable JsonObject vibrancy, boolean slowDevice) {
        if (vibrancy == null) {
            SettingsMerge merge = new SettingsMerge(liteLights, new VibrancyValues(new JsonObject(), slowDevice));
            if (liteLights != null) {
                merge.liteLightsOnly();
            }
            return merge.result;
        }
        VibrancyValues values = new VibrancyValues(vibrancy, slowDevice);
        boolean isOff = !values.on("general.modEnabled");
        if (!isOff || liteLights == null) {
            Result result = new SettingsMerge(liteLights, values).both();
            if (isOff) {
                result.options().addProperty("general.enabled", false);
            }
            return result;
        }
        // LiteLights was on beside a Vibrancy that was off: it looks the same, and the effects can be had back
        Result off = new SettingsMerge(liteLights, values.with(EFFECTS_OFF)).both();
        Result on = new SettingsMerge(liteLights, values.spelledOut(EFFECTS_OFF.keySet())).both();
        for (String id : on.options().keySet()) {
            if (!on.options().get(id).equals(off.options().get(id))) {
                off.formerVibrancy().add(id, on.options().get(id));
            }
        }
        return off;
    }

    /** The step of the settings file from LiteLights' last schema to the first with both mods' settings. */
    static void foldLiteLights(JsonObject root) {
        if (Json.object(root, "options") == null) {
            return;
        }
        Result folded = merge(root, null, false);
        root.add("options", folded.options());
    }

    private void liteLightsOnly() {
        copyLiteLights();
        JsonObject options = result.options();
        Boolean shadows = liteLightsSwitch(OLD_WORLD_SHADOWS);
        Boolean entities = liteLightsSwitch(OLD_ENTITY_SHADOWS);
        if (shadows != null) {
            put("lighting.mode", shadows ? LightingMode.LITE : LightingMode.VANILLA);
            options.remove(OLD_WORLD_SHADOWS);
        }
        if (entities != null) {
            put("shadows.mobs", LightingPlan.mobShadows(entities, true));
            options.remove(OLD_ENTITY_SHADOWS);
        }
        if (liteLightsHadOn(OLD_WORLD_SHADOWS) && liteLightsHadOn(OLD_ENTITY_SHADOWS)) {
            put("shadows.round", RoundShadows.ALWAYS_HIDE);
        }
    }

    private Result both() {
        if (liteLights != null) {
            liteLightsOnly();
        }
        copyVibrancy();
        boolean liteSun = liteLightsHadOn(OLD_WORLD_SHADOWS);
        boolean realtimeSun = vibrancy.on("skyLights.enabled");
        lightingMode(liteSun, realtimeSun);
        shadowMap(liteSun, realtimeSun);
        mobShadows(liteSun, realtimeSun);
        followingRows();
        shine();
        relief();
        bouncedLight();
        if (vibrancy.chose("appearance.vanillaLight")) {
            result.options().addProperty("lights.smooth", vibrancy.text("appearance.vanillaLight").equals("smooth"));
        }
        return result;
    }

    private void copyLiteLights() {
        for (Map.Entry<String, JsonElement> entry : liteLights.entrySet()) {
            JsonObject target = switch (entry.getKey()) {
                case "options" -> result.options();
                case ConfigFile.MOD_DEFAULTS -> result.modDefaults();
                case "modules" -> result.modules();
                default -> null;
            };
            if (target != null && entry.getValue().isJsonObject()) {
                entry.getValue().getAsJsonObject().entrySet().forEach(value -> target.add(value.getKey(), value.getValue().deepCopy()));
            } else if (!entry.getKey().equals("schema")) {
                result.rest().add(entry.getKey(), entry.getValue());
            }
        }
        for (String speedUp : List.of("general.speed_ups.ambient_particle_cache", "general.speed_ups.renderer_lookup")) {
            Boolean isOn = liteLightsSwitch(speedUp);
            if (isOn != null) {
                put(speedUp, isOn ? Automatic.AUTOMATIC : Automatic.OFF);
            }
        }
    }

    private void copyVibrancy() {
        result.notUnderstoodVibrancy().addAll(vibrancy.notUnderstood());
        COPIED.forEach((oldId, id) -> {
            if (vibrancy.chose(oldId)) {
                result.options().add(id, vibrancy.get(oldId));
            }
        });
        if (!vibrancy.chose("appearance.removeFaceShading")) {
            // on in Vibrancy, but off for everyone who never had it
            result.options().addProperty("lights.even_mob_shading", vibrancy.on("appearance.removeFaceShading"));
        }
    }

    private void lightingMode(boolean liteSun, boolean realtimeSun) {
        // ray tracing without shadows of lamps had nothing to trace
        boolean rayTracing = vibrancy.on("rayTracing.enabled") && vibrancy.on("blockLights.raytraced.enabled");
        LightingPlan.Choices choices = LightingPlan.choicesFor(liteSun, realtimeSun, rayTracing);
        put("lighting.mode", choices.mode());
        if (choices.mode() == LightingMode.RAY_TRACED) {
            put("lighting.traced_sun", choices.tracedSun());
        }
        if (choices.liteShade()) {
            result.options().addProperty("lighting.lite_shade", true);
        }
    }

    /** Distance and detail of the sun's shadow map. */
    private void shadowMap(boolean liteSun, boolean realtimeSun) {
        int liteReach = liteLightsNumber("shadows.reach", LITELIGHTS_REACH);
        if (liteLights == null) {
            result.options().addProperty("shadows.reach", VIBRANCY_REACH);
        } else if (realtimeSun && liteReach < VIBRANCY_REACH) {
            result.options().addProperty("shadows.reach", VIBRANCY_REACH);
            disagree("the shadow distance", liteReach, VIBRANCY_REACH, VIBRANCY_REACH);
        }

        int resolution = vibrancy.number("skyLights.resolution");
        boolean chose = vibrancy.chose("skyLights.resolution");
        ShadowDetail liteDetail = liteLightsDetail();
        int liteSize = LightingPlan.sunMapSize(liteDetail, liteLightsNumber("shadows.custom_size", LITELIGHTS_CUSTOM_SIZE));
        boolean liteChose = liteLights != null && liteDetail != LITELIGHTS_DETAIL;
        boolean takeVibrancys;
        if (liteSun && realtimeSun) {
            takeVibrancys = resolution > liteSize;
        } else if (liteSun || realtimeSun) {
            takeVibrancys = realtimeSun;
        } else {
            takeVibrancys = liteLights == null || chose && !liteChose;
        }
        if (takeVibrancys) {
            put("shadows.detail", LightingPlan.detailFor(resolution));
        }
        if (liteLights != null && (chose || realtimeSun) && resolution != liteSize) {
            disagree("the size of the sun's shadow map", liteSize, resolution, takeVibrancys ? resolution : liteSize);
        }
    }

    private void mobShadows(boolean liteSun, boolean realtimeSun) {
        boolean lites = liteLightsHadOn(OLD_ENTITY_SHADOWS);
        boolean vibrancys = vibrancy.on("entityShadows.enabled");
        boolean inSun;
        if (liteSun && realtimeSun) {
            inSun = lites || vibrancys;
        } else if (liteSun || realtimeSun) {
            inSun = liteSun ? lites : vibrancys;
        } else {
            inSun = liteLights != null ? lites : vibrancys;
        }
        MobShadows mobs = LightingPlan.mobShadows(inSun, vibrancys);
        if (liteLights != null || vibrancy.chose("entityShadows.enabled")) {
            put("shadows.mobs", mobs);
        }
        if (liteLights != null && lites != vibrancys) {
            disagree("mob shadows", lites, vibrancys, EnumOption.storedName(mobs));
        }

        result.options().remove("shadows.round");
        if (liteSun && lites) {
            put("shadows.round", RoundShadows.ALWAYS_HIDE);
        } else if (vibrancy.chose("entityShadows.hideVanillaShadows")) {
            put("shadows.round", vibrancy.on("entityShadows.hideVanillaShadows") ? RoundShadows.HIDE_WHERE_REAL : RoundShadows.KEEP);
        }
    }

    /** Rows that follow another one unless they were set to something else. */
    private void followingRows() {
        String sun = "skyLights.entityShadowDistance";
        String torches = "entityShadows.distance";
        if (vibrancy.chose(sun) || vibrancy.chose(torches)) {
            follow("shadows.mob_distance_torches", vibrancy.number(torches) * 2 == vibrancy.number(sun), vibrancy.get(torches));
        }
        String lamps = "blockLights.raytraced.brightness";
        String small = "blockLights.subtle.brightness";
        if (vibrancy.chose(lamps) || vibrancy.chose(small)) {
            follow("lights.small_brightness", vibrancy.get(small).equals(vibrancy.get(lamps)), vibrancy.get(small));
        }
    }

    /** Vibrancy's faux PBR (Full) and its highlights on metal, each of which had a strength. */
    private void shine() {
        boolean full = vibrancy.on("fauxPbr.enabled");
        boolean onMetal = vibrancy.on("specularReflections.enabled");
        if (vibrancy.chose("fauxPbr.enabled") || vibrancy.chose("specularReflections.enabled")) {
            put("surfaces.shine", full ? Shine.FULL : onMetal ? Shine.SIMPLE : Shine.OFF);
        }
        JsonPrimitive strength = vibrancy.get("fauxPbr.strength");
        JsonPrimitive metalStrength = vibrancy.get("specularReflections.strength");
        boolean choseMetal = vibrancy.chose("specularReflections.strength");
        if (full || vibrancy.chose("fauxPbr.strength")) {
            result.options().add("surfaces.shine_strength", strength);
            follow("surfaces.metal_strength", metalStrength.equals(strength), metalStrength);
        } else if (choseMetal) {
            result.options().add("surfaces.shine_strength", metalStrength);
        }
        if (full && !onMetal) {
            result.options().addProperty("surfaces.metal_strength", 0.0F);
        }
    }

    private void relief() {
        if (vibrancy.chose("rakingLight.enabled")) {
            put("surfaces.relief", vibrancy.on("rakingLight.enabled") ? Relief.SIDE_LIGHT : Relief.OFF);
        }
        if (vibrancy.chose("rakingLight.strength")) {
            result.options().add("surfaces.depth_strength", vibrancy.get("rakingLight.strength"));
        }
    }

    /** These two came with the last version of Vibrancy's file, under the ids they have here. 0 bounces is automatic. */
    private void bouncedLight() {
        if (vibrancy.chose("lighting.bounce_rays")) {
            result.options().add("lighting.bounce_rays", vibrancy.get("lighting.bounce_rays"));
        }
        if (vibrancy.number("lighting.bounces") > 0) {
            result.options().add("lighting.bounces", vibrancy.get("lighting.bounces"));
        }
    }

    private void follow(String id, boolean isSame, JsonPrimitive own) {
        result.options().add(id, isSame ? new JsonPrimitive("follow") : own);
    }

    private void put(String id, Enum<?> choice) {
        result.options().addProperty(id, EnumOption.storedName(choice));
    }

    private void disagree(String what, Object liteLightsValue, Object vibrancyValue, Object taken) {
        result.disagreements().add(what + ": LiteLights " + liteLightsValue + ", Vibrancy " + vibrancyValue + ". It is now " + taken + ".");
    }

    /** A switch in LiteLights' file, null where it has none. */
    private @Nullable Boolean liteLightsSwitch(String id) {
        JsonElement saved = liteLightsOption(id);
        if (saved == null) {
            return null;
        }
        if (saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isBoolean()) {
            return saved.getAsBoolean();
        }
        if (!result.notUnderstoodLiteLights().contains(id)) {
            result.notUnderstoodLiteLights().add(id);
        }
        return null;
    }

    private int liteLightsNumber(String id, int usual) {
        JsonElement saved = liteLightsOption(id);
        return saved != null && saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isNumber() ? saved.getAsInt() : usual;
    }

    private ShadowDetail liteLightsDetail() {
        JsonElement saved = liteLightsOption("shadows.detail");
        for (ShadowDetail detail : ShadowDetail.values()) {
            if (new JsonPrimitive(EnumOption.storedName(detail)).equals(saved)) {
                return detail;
            }
        }
        return LITELIGHTS_DETAIL;
    }

    /** Whether a switch of LiteLights was on; both that are asked about were by default. */
    private boolean liteLightsHadOn(String id) {
        return liteLights != null && !Boolean.FALSE.equals(liteLightsSwitch(id));
    }

    private @Nullable JsonElement liteLightsOption(String id) {
        JsonObject saved = liteLights == null ? null : Json.object(liteLights, "options");
        return saved == null ? null : saved.get(id);
    }

    /** What Vibrancy's file said, with the defaults of the version that wrote it for the rest. */
    private static final class VibrancyValues {
        private final Map<String, JsonPrimitive> chosen = new HashMap<>();
        private final List<String> notUnderstood = new ArrayList<>();
        private final boolean slowDevice;

        VibrancyValues(JsonObject file, boolean slowDevice) {
            this.slowDevice = slowDevice;
            for (Map.Entry<String, JsonElement> entry : file.entrySet()) {
                OldVibrancySetting setting = OldVibrancySetting.ALL.get(entry.getKey());
                JsonPrimitive value = setting == null ? null : setting.read(entry.getValue());
                if (value == null) {
                    notUnderstood.add(entry.getKey());
                } else {
                    chosen.put(entry.getKey(), value);
                }
            }
        }

        private VibrancyValues(VibrancyValues from) {
            slowDevice = from.slowDevice;
            chosen.putAll(from.chosen);
            notUnderstood.addAll(from.notUnderstood);
        }

        VibrancyValues with(Map<String, JsonPrimitive> others) {
            VibrancyValues changed = new VibrancyValues(this);
            changed.chosen.putAll(others);
            return changed;
        }

        /** With these said outright where they had their default, so that the result has their rows too. */
        VibrancyValues spelledOut(Set<String> ids) {
            VibrancyValues changed = new VibrancyValues(this);
            ids.forEach(id -> changed.chosen.put(id, get(id)));
            return changed;
        }

        List<String> notUnderstood() {
            return notUnderstood;
        }

        boolean chose(String id) {
            return chosen.containsKey(id);
        }

        JsonPrimitive get(String id) {
            JsonPrimitive value = chosen.get(id);
            return value != null ? value : OldVibrancySetting.of(id).defaultFor(slowDevice);
        }

        boolean on(String id) {
            return get(id).getAsBoolean();
        }

        int number(String id) {
            return get(id).getAsInt();
        }

        String text(String id) {
            return get(id).getAsString();
        }
    }
}
