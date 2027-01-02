package com.thenathe.lightwork.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.config.LightOptions.Relief;
import com.thenathe.lightwork.config.LightOptions.RoundShadows;
import com.thenathe.lightwork.config.LightOptions.Shine;
import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import com.thenathe.lightwork.config.LightworkOptions.MobShadows;
import com.thenathe.lightwork.config.OldSettings.Json;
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
     * @param formerLighting with Vibrancy's effects imported as off, what their rows would be with them on
     * @param disagreements a line for the log for every setting the files disagree about
     */
    record Result(JsonObject options, JsonObject modDefaults, JsonObject modules, JsonObject rest, JsonObject formerLighting,
                  List<String> disagreements, List<String> notUnderstoodLightwork, List<String> notUnderstoodLighting) {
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

    /**
     * Rows of {@link #COPIED} that are gone since every shadow comes from a grid ray. A file from before still brings their
     * values along, which stay in it unread.
     */
    static final Set<String> RETIRED = Set.of("lights.redraws", "lights.moving_redraws", "shadows.chests", "shadows.mob_torches",
            "shadows.rays_at_edges", "shadows.mobs_traced");

    static final String OLD_WORLD_SHADOWS = "shadows.world_shadows";
    static final String OLD_ENTITY_SHADOWS = "shadows.entities";
    /** How far Vibrancy's sky light cast shadows, which it had no setting for. */
    private static final int LIGHTING_REACH = 256;
    // LiteLights' defaults, for entries its file doesn't have
    private static final int LIGHTWORK_REACH = 192;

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

    private final @Nullable JsonObject formerLightwork;
    private final LightingValues lighting;
    private final Result result = new Result();

    private SettingsMerge(@Nullable JsonObject formerLightwork, LightingValues lighting) {
        this.formerLightwork = formerLightwork;
        this.lighting = lighting;
    }

    /**
     * @param liteLights LiteLights' file at its last schema, or null without one
     * @param vibrancy   Vibrancy's file, or null without one
     * @param slowDevice whether the graphics device is one that Vibrancy had other defaults for
     */
    static Result merge(@Nullable JsonObject formerLightwork, @Nullable JsonObject lighting, boolean slowDevice) {
        if (lighting == null) {
            SettingsMerge merge = new SettingsMerge(formerLightwork, new LightingValues(new JsonObject(), slowDevice));
            if (formerLightwork != null) {
                merge.lightworkOnly();
            }
            return merge.result;
        }
        LightingValues values = new LightingValues(lighting, slowDevice);
        boolean isOff = !values.on("general.modEnabled");
        if (!isOff || formerLightwork == null) {
            Result result = new SettingsMerge(formerLightwork, values).both();
            if (isOff) {
                result.options().addProperty("general.enabled", false);
            }
            return result;
        }
        // LiteLights was on beside a Vibrancy that was off: it looks the same, and the effects can be had back
        Result off = new SettingsMerge(formerLightwork, values.with(EFFECTS_OFF)).both();
        Result on = new SettingsMerge(formerLightwork, values.spelledOut(EFFECTS_OFF.keySet())).both();
        for (String id : on.options().keySet()) {
            if (!on.options().get(id).equals(off.options().get(id))) {
                off.formerLighting().add(id, on.options().get(id));
            }
        }
        return off;
    }

    /** The step of the settings file from LiteLights' last schema to the first with both mods' settings. */
    static void foldFormerSettings(JsonObject root) {
        if (Json.object(root, "options") == null) {
            return;
        }
        Result folded = merge(root, null, false);
        root.add("options", folded.options());
    }

    private void lightworkOnly() {
        copyLightwork();
        JsonObject options = result.options();
        Boolean shadows = lightworkSwitch(OLD_WORLD_SHADOWS);
        Boolean entities = lightworkSwitch(OLD_ENTITY_SHADOWS);
        if (shadows != null) {
            put("lighting.mode", shadows ? LightingMode.GRID : LightingMode.VANILLA);
            options.remove(OLD_WORLD_SHADOWS);
        }
        if (entities != null) {
            put("shadows.mobs", LightingPlan.mobShadows(entities, true));
            options.remove(OLD_ENTITY_SHADOWS);
        }
        if (lightworkHadOn(OLD_WORLD_SHADOWS) && lightworkHadOn(OLD_ENTITY_SHADOWS)) {
            put("shadows.round", RoundShadows.ALWAYS_HIDE);
        }
    }

    private Result both() {
        if (formerLightwork != null) {
            lightworkOnly();
        }
        copyLighting();
        boolean gridSun = lightworkHadOn(OLD_WORLD_SHADOWS);
        boolean realtimeSun = lighting.on("skyLights.enabled");
        lightingMode(gridSun, realtimeSun);
        shadowReach(gridSun, realtimeSun);
        mobShadows(gridSun, realtimeSun);
        followingRows();
        shine();
        relief();
        bouncedLight();
        if (lighting.chose("appearance.vanillaLight")) {
            result.options().addProperty("lights.smooth", lighting.text("appearance.vanillaLight").equals("smooth"));
        }
        return result;
    }

    private void copyLightwork() {
        for (Map.Entry<String, JsonElement> entry : formerLightwork.entrySet()) {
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
    }

    private void copyLighting() {
        result.notUnderstoodLighting().addAll(lighting.notUnderstood());
        COPIED.forEach((oldId, id) -> {
            if (lighting.chose(oldId)) {
                result.options().add(id, lighting.get(oldId));
            }
        });
        if (!lighting.chose("appearance.removeFaceShading")) {
            // on in Vibrancy, but off for everyone who never had it
            result.options().addProperty("lights.even_mob_shading", lighting.on("appearance.removeFaceShading"));
        }
    }

    private void lightingMode(boolean gridSun, boolean realtimeSun) {
        // ray tracing without shadows of lamps had nothing to trace
        boolean rayTracing = lighting.on("rayTracing.enabled") && lighting.on("blockLights.raytraced.enabled");
        LightingPlan.Choices choices = LightingPlan.choicesFor(gridSun, realtimeSun, rayTracing);
        put("lighting.mode", choices.storedMode());
        result.options().addProperty("lighting.grid_sunlight", choices.gridSunlight());
        if (choices.mode() == LightingMode.RAY_TRACED) {
            put("lighting.traced_sun", choices.tracedSun());
        }
    }

    /** How far the sun's shadows reach. The size of its shadow map, which the files also had, means nothing to grid rays. */
    private void shadowReach(boolean gridSun, boolean realtimeSun) {
        int gridReach = lightworkNumber("shadows.reach", LIGHTWORK_REACH);
        if (formerLightwork == null) {
            result.options().addProperty("shadows.reach", LIGHTING_REACH);
        } else if (realtimeSun && gridReach < LIGHTING_REACH) {
            result.options().addProperty("shadows.reach", LIGHTING_REACH);
            disagree("the shadow distance", gridReach, LIGHTING_REACH, LIGHTING_REACH);
        }
    }

    private void mobShadows(boolean gridSun, boolean realtimeSun) {
        boolean inLightwork = lightworkHadOn(OLD_ENTITY_SHADOWS);
        boolean inLighting = lighting.on("entityShadows.enabled");
        boolean inSun;
        if (gridSun && realtimeSun) {
            inSun = inLightwork || inLighting;
        } else if (gridSun || realtimeSun) {
            inSun = gridSun ? inLightwork : inLighting;
        } else {
            inSun = formerLightwork != null ? inLightwork : inLighting;
        }
        MobShadows mobs = LightingPlan.mobShadows(inSun, inLighting);
        if (formerLightwork != null || lighting.chose("entityShadows.enabled")) {
            put("shadows.mobs", mobs);
        }
        if (formerLightwork != null && inLightwork != inLighting) {
            disagree("mob shadows", inLightwork, inLighting, EnumOption.storedName(mobs));
        }

        result.options().remove("shadows.round");
        if (gridSun && inLightwork) {
            put("shadows.round", RoundShadows.ALWAYS_HIDE);
        } else if (lighting.chose("entityShadows.hideVanillaShadows")) {
            put("shadows.round", lighting.on("entityShadows.hideVanillaShadows") ? RoundShadows.HIDE_WHERE_REAL : RoundShadows.KEEP);
        }
    }

    /** Rows that follow another one unless they were set to something else. */
    private void followingRows() {
        String sun = "skyLights.entityShadowDistance";
        String torches = "entityShadows.distance";
        if (lighting.chose(sun) || lighting.chose(torches)) {
            follow("shadows.mob_distance_torches", lighting.number(torches) * 2 == lighting.number(sun), lighting.get(torches));
        }
        String lamps = "blockLights.raytraced.brightness";
        String small = "blockLights.subtle.brightness";
        if (lighting.chose(lamps) || lighting.chose(small)) {
            follow("lights.small_brightness", lighting.get(small).equals(lighting.get(lamps)), lighting.get(small));
        }
    }

    /** Vibrancy's faux PBR (Full) and its highlights on metal, each of which had a strength. */
    private void shine() {
        boolean full = lighting.on("fauxPbr.enabled");
        boolean onMetal = lighting.on("specularReflections.enabled");
        if (lighting.chose("fauxPbr.enabled") || lighting.chose("specularReflections.enabled")) {
            put("surfaces.shine", full ? Shine.FULL : onMetal ? Shine.SIMPLE : Shine.OFF);
        }
        JsonPrimitive strength = lighting.get("fauxPbr.strength");
        JsonPrimitive metalStrength = lighting.get("specularReflections.strength");
        boolean choseMetal = lighting.chose("specularReflections.strength");
        if (full || lighting.chose("fauxPbr.strength")) {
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
        if (lighting.chose("rakingLight.enabled")) {
            put("surfaces.relief", lighting.on("rakingLight.enabled") ? Relief.SIDE_LIGHT : Relief.OFF);
        }
        if (lighting.chose("rakingLight.strength")) {
            result.options().add("surfaces.depth_strength", lighting.get("rakingLight.strength"));
        }
    }

    /** These two came with the last version of Vibrancy's file, under the ids they have here. 0 bounces is automatic. */
    private void bouncedLight() {
        if (lighting.chose("lighting.bounce_rays")) {
            result.options().add("lighting.bounce_rays", lighting.get("lighting.bounce_rays"));
        }
        if (lighting.number("lighting.bounces") > 0) {
            result.options().add("lighting.bounces", lighting.get("lighting.bounces"));
        }
    }

    private void follow(String id, boolean isSame, JsonPrimitive own) {
        result.options().add(id, isSame ? new JsonPrimitive("follow") : own);
    }

    private void put(String id, Enum<?> choice) {
        result.options().addProperty(id, EnumOption.storedName(choice));
    }

    private void disagree(String what, Object lightworkValue, Object lightingValue, Object taken) {
        result.disagreements().add(what + ": LiteLights " + lightworkValue + ", Vibrancy " + lightingValue + ". It is now " + taken + ".");
    }

    /** A switch in LiteLights' file, null where it has none. */
    private @Nullable Boolean lightworkSwitch(String id) {
        JsonElement saved = lightworkOption(id);
        if (saved == null) {
            return null;
        }
        if (saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isBoolean()) {
            return saved.getAsBoolean();
        }
        if (!result.notUnderstoodLightwork().contains(id)) {
            result.notUnderstoodLightwork().add(id);
        }
        return null;
    }

    private int lightworkNumber(String id, int usual) {
        JsonElement saved = lightworkOption(id);
        return saved != null && saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isNumber() ? saved.getAsInt() : usual;
    }

    /** Whether a switch of LiteLights was on; both that are asked about were by default. */
    private boolean lightworkHadOn(String id) {
        return formerLightwork != null && !Boolean.FALSE.equals(lightworkSwitch(id));
    }

    private @Nullable JsonElement lightworkOption(String id) {
        JsonObject saved = formerLightwork == null ? null : Json.object(formerLightwork, "options");
        return saved == null ? null : saved.get(id);
    }

    /** What Vibrancy's file said, with the defaults of the version that wrote it for the rest. */
    private static final class LightingValues {
        private final Map<String, JsonPrimitive> chosen = new HashMap<>();
        private final List<String> notUnderstood = new ArrayList<>();
        private final boolean slowDevice;

        LightingValues(JsonObject file, boolean slowDevice) {
            this.slowDevice = slowDevice;
            for (Map.Entry<String, JsonElement> entry : file.entrySet()) {
                OldLightingSetting setting = OldLightingSetting.ALL.get(entry.getKey());
                JsonPrimitive value = setting == null ? null : setting.read(entry.getValue());
                if (value == null) {
                    notUnderstood.add(entry.getKey());
                } else {
                    chosen.put(entry.getKey(), value);
                }
            }
        }

        private LightingValues(LightingValues from) {
            slowDevice = from.slowDevice;
            chosen.putAll(from.chosen);
            notUnderstood.addAll(from.notUnderstood);
        }

        LightingValues with(Map<String, JsonPrimitive> others) {
            LightingValues changed = new LightingValues(this);
            changed.chosen.putAll(others);
            return changed;
        }

        /** With these said outright where they had their default, so that the result has their rows too. */
        LightingValues spelledOut(Set<String> ids) {
            LightingValues changed = new LightingValues(this);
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
            return value != null ? value : OldLightingSetting.of(id).defaultFor(slowDevice);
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
