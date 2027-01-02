package com.thenathe.lightwork.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thenathe.lightwork.api.FormerSettings;
import com.thenathe.lightwork.api.SettingsFile;
import java.util.List;
import java.util.function.Consumer;

/**
 * The steps that bring an older settings file up to the current schema. Each step takes the
 * whole file at {@code fromSchema} and leaves it at {@code fromSchema + 1}. Steps must only move
 * or rename values, never drop them: anything a step doesn't understand stays where it is.
 *
 * <p>Schema 1 is the first release's layout. A file without a schema number is read as schema 1.
 * Schema 2 (0.1.5) stores the jump splash as a choice. Schema 3 (0.9.7) has four glint sliders
 * where Glint softness was. Schema 4 (visual-snow-120) stores Snowy leaves as a choice. Schema 5
 * (water-124) has two dust rows where Dust specks was. Schema 6 (1.3.0, Minecraft 26.4) has no Dynamic
 * clouds. Schema 7 (1.3.7) has a row of its own for each source of mist that was part of another row.
 * Schema 8 is the first of lightwork.json, with Vibrancy's settings in the same list: the sun's shadows
 * are part of Lighting and shadows and creature shadows part of Mob shadows ({@link SettingsMerge}).
 * Schema 9 has a slider for the relief's side light and one for its depth, which had one together.
 * Schema 10 has a row for how often Realtime draws its shadow map, where Gliding shadows had a say.
 * Schema 11 has no switch over the pixel lock of shadows and sunbeams, the only two left to choose.
 * Schema 12 has Shadow detail at Automatic for new players only.
 * Schema 13 has Soften shadow edges for every shadow, where Smooth ray traced edges had lamps with rays.
 * Schema 14 has grid rays for every shadow and none of the rows about shadow maps, whose values stay in the file unread.
 * Schema 15 has one row for the strength of all sunbeams, one for all weather on glass and a cloud density that is always shared.
 * Schema 16 has no names of the three mods Lightwork was made from, and the engine module's settings as its part "engine",
 * which SettingsStore reads and writes.
 * The trial jars of grid rays and of torch shadows changed rows and wrote schema 13, as the builds with shadow maps did:
 * {@link #gridRays} only fills in rows the file doesn't have, so it is right for a file of either.
 */
public record ConfigMigrations(int currentSchema, List<Step> steps) {
    public static final int CURRENT_SCHEMA = SettingsFile.SCHEMA;
    /** The last schema of litelights.json, which {@link OldSettings} still reads. */
    static final int LAST_FORMER_SCHEMA = 7;
    /** Glint softness's default before 0.9.7: a file holding it was never changed there. */
    static final float OLD_GLINT_SOFTNESS_DEFAULT = 0.15f;

    /** Rows of test builds of 2.2.0 that no release had: sticks among leaves, where branches are, and a second way to light blocks by torches. */
    private static final List<String> NEVER_RELEASED = List.of("shapes.branch_place", "shapes.leaf_sticks_amount",
            "lights.torch_light");

    public record Step(int fromSchema, String what, Consumer<JsonObject> apply) {
    }

    /** The real chain. Add a step here, and raise {@link SettingsFile#SCHEMA}, whenever the layout changes. */
    public static ConfigMigrations standard() {
        return new ConfigMigrations(CURRENT_SCHEMA, List.of(
                new Step(1, "jump splash: on/off becomes Off, Basic or Advanced", ConfigMigrations::jumpSplashChoices),
                new Step(2, "glint: a changed Glint softness carries over to Water glint softness", ConfigMigrations::glintSliders),
                new Step(3, "snowy leaves: on/off and the leaves' look become Off, Tops only or Whole block",
                        ConfigMigrations::snowyLeavesChoices),
                new Step(4, "dust: the Dust specks switch becomes Above ground and Below ground", ConfigMigrations::dustRows),
                new Step(5, "clouds: the Dynamic clouds are gone, a saved Dynamic becomes Layered", ConfigMigrations::dynamicCloudsToLayered),
                new Step(6, "mist: Sand drifts, End mist and Nether ash haze start from the rows they were part of",
                        ConfigMigrations::mistRows),
                new Step(LAST_FORMER_SCHEMA, "light: shadows on/off and Creature shadows become part of the choices shared with Vibrancy",
                        SettingsMerge::foldFormerSettings),
                new Step(8, "relief: Relief strength becomes Side light intensity and Depth intensity", ConfigMigrations::reliefIntensities),
                new Step(9, "shadows: Gliding shadows switched off becomes Every frame in Realtime", ConfigMigrations::realtimeUpdates),
                new Step(10, "pixel lock: a master switch that was off turns off the shadows' and the sunbeams' own", ConfigMigrations::pixelLockSwitches),
                new Step(11, "shadows: Shadow detail stays at Sharpest where the file didn't say, which is no longer the default",
                        ConfigMigrations::keepShadowDetail),
                new Step(12, "shadows: Smooth ray traced edges becomes Soften shadow edges", ConfigMigrations::softShadowEdges),
                new Step(13, "shadows: Fully ray traced sun and moon becomes the two Grid rays rows switched off, and a chosen "
                        + "Shadow distance isn't replaced by the land's edge", ConfigMigrations::gridRays),
                new Step(14, "merged rows: the strength of underwater sunbeams, frost and dust on glass and the clouds' shared density "
                        + "go by the rows that took them in", ConfigMigrations::mergedRows),
                new Step(15, "names: what had LiteLights', Vibrancy's or Headroom's name has the one of today, and the lighting mode Lite is Grid", FormerSettings::rename)));
    }

    /**
     * 0.1.5: the jump splash switch became a choice. Off stays Off; on, which was the default, takes
     * the new default, Advanced.
     */
    static void jumpSplashChoices(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement splash = values.get("water.jump_splash");
        if (splash != null && splash.isJsonPrimitive() && splash.getAsJsonPrimitive().isBoolean()) {
            values.addProperty("water.jump_splash", splash.getAsBoolean() ? "advanced" : "off");
        }
    }

    /**
     * 0.9.7: one Glint softness slider became four glint sliders. A softness the player changed
     * becomes the water's softness, at the place on the new slider that gives the same look
     * ({@link GlintScale#waterSliderForOldSoftness}); one left at the old default takes the new
     * defaults. The old value stays in the file, kept for the option that is gone, and a water
     * softness the file already has is never overwritten.
     */
    static void glintSliders(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement softness = values.get("lighting.glint_softness");
        if (softness == null || !softness.isJsonPrimitive() || !softness.getAsJsonPrimitive().isNumber()
                || values.has("lighting.glint_water_softness")) {
            return;
        }
        float old = softness.getAsFloat();
        if (Float.isNaN(old) || Math.abs(old - OLD_GLINT_SOFTNESS_DEFAULT) < 0.001f) {
            return;
        }
        float slider = Math.round(GlintScale.waterSliderForOldSoftness(old) * 100.0f) / 100.0f;
        values.addProperty("lighting.glint_water_softness", slider);
    }

    /**
     * visual-snow-120: the Snowy leaves and ground switch and the Visual Snow page's leaves look
     * became one choice. Off stays Off; on, which was the default, takes the look the file has,
     * Whole block unless Tops only was picked. Far terrain has drawn the saved look whatever the
     * Visual snow switch, so a Tops only saved with that switch off still counts. The old look stays
     * in the file, unread.
     */
    static void snowyLeavesChoices(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement leaves = values.get("weather.snowy_leaves");
        boolean on;
        if (leaves == null) {
            on = true;
        } else if (leaves.isJsonPrimitive() && leaves.getAsJsonPrimitive().isBoolean()) {
            on = leaves.getAsBoolean();
        } else {
            return;
        }
        JsonElement look = values.get("weather.visual_snow.leaves");
        boolean tops = look != null && look.isJsonPrimitive() && "tops".equals(look.getAsString());
        if (leaves == null && !tops) {
            return;
        }
        values.addProperty("weather.snowy_leaves", !on ? "off" : tops ? "tops" : "whole");
    }

    /**
     * water-124: the Dust specks switch became two choices, how much dust above ground and below
     * it. Off stays Off on both; on, which was the default, takes the new defaults (Clean above
     * ground, Dusty, as much as before, below it). The old switch stays in the file, unread, and a
     * row the file already has is never overwritten.
     */
    static void dustRows(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement dust = values.get("particles.dust");
        if (dust == null || !dust.isJsonPrimitive() || !dust.getAsJsonPrimitive().isBoolean() || dust.getAsBoolean()) {
            return;
        }
        for (String row : new String[] {"particles.dust_above_ground", "particles.dust_below_ground"}) {
            if (!values.has(row)) {
                values.addProperty(row, "off");
            }
        }
    }

    /** Runs every step from {@code schema} up; returns the schema the file ends at. */
    public int migrate(JsonObject root, int schema) {
        return migrate(root, schema, currentSchema);
    }

    int migrate(JsonObject root, int schema, int to) {
        int at = schema;
        while (at < to) {
            int from = at;
            Step step = steps.stream().filter(candidate -> candidate.fromSchema() == from).findFirst()
                    .orElseThrow(() -> new IllegalStateException("No migration from schema " + from));
            step.apply().accept(root);
            at++;
        }
        return at;
    }

    /**
     * 1.3.0 (Minecraft 26.4): the Dynamic clouds were retired. A saved Dynamic becomes Layered, the nearest look that
     * still follows the weather. The Dynamic clouds' own rows (Cloud quality) stay in the file, unread.
     */
    static void dynamicCloudsToLayered(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement clouds = values.get("sky.clouds");
        if (clouds != null && clouds.isJsonPrimitive() && "dynamic".equals(clouds.getAsString())) {
            values.addProperty("sky.clouds", "layered");
        }
    }

    /**
     * 1.3.7 (the owner's mist decision): each source of mist the Mist field draws has a row of its
     * own, and three of them were part of another row. Sand drifts takes Drifting sand's value and End
     * mist Motes'; Nether ash haze is on unless Below ground (the dust specks under the sky, which the
     * Nether's ash followed) was Off. The rows they came from keep their values, a row the file already
     * has is never overwritten, and an unreadable value is left alone. Mist style, whose 3D puffs and
     * Classic billboards are gone, stays in the file, unread: every style now draws the Mist field.
     */
    static void mistRows(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        copySwitch(values, "weather.drifting_sand", "weather.sand_drifts");
        copySwitch(values, "dimensions.end.motes", "dimensions.end.mist");
        JsonElement belowGround = values.get("particles.dust_below_ground");
        if (belowGround != null && belowGround.isJsonPrimitive() && belowGround.getAsJsonPrimitive().isString()
                && !values.has("dimensions.nether.ash_haze")) {
            values.addProperty("dimensions.nether.ash_haze", !"off".equals(belowGround.getAsString()));
        }
    }

    /**
     * Relief strength was that of the side light and of the depth. The side light keeps its id, and the
     * depth starts from the same value.
     */
    static void reliefIntensities(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement strength = values.get("surfaces.relief_strength");
        if (strength != null && strength.isJsonPrimitive() && strength.getAsJsonPrimitive().isNumber() && !values.has("surfaces.depth_strength")) {
            values.add("surfaces.depth_strength", strength);
        }
    }

    /**
     * With Gliding shadows off Realtime drew its map in every frame, which is a choice of its own row now. Gliding shadows
     * keeps its value, for the other modes.
     */
    static void realtimeUpdates(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement glide = values.get("shadows.glide");
        if (glide != null && glide.isJsonPrimitive() && glide.getAsJsonPrimitive().isBoolean() && !glide.getAsBoolean()
                && !values.has("shadows.realtime_updates")) {
            values.addProperty("shadows.realtime_updates", "every_frame");
        }
    }

    /**
     * Pixel lock had a switch over all of its rows. With that off, shadows and sunbeams were smooth
     * whatever their own rows said, so both are now off; on, the rows already say what the player saw.
     * The switch and the rows of the effects that are always locked stay in the file, unread.
     */
    static void pixelLockSwitches(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement master = values.get("general.pixel_lock");
        if (master != null && master.isJsonPrimitive() && master.getAsJsonPrimitive().isBoolean() && !master.getAsBoolean()) {
            values.addProperty("general.pixel_lock.shadows", false);
            values.addProperty("general.pixel_lock.sunbeams", false);
        }
    }

    /** Sharpest was the default until Automatic was. */
    static void keepShadowDetail(JsonObject root) {
        JsonElement options = root.get("options");
        if (options != null && options.isJsonObject() && !options.getAsJsonObject().has("shadows.detail")) {
            options.getAsJsonObject().addProperty("shadows.detail", "sharpest");
        }
    }

    /**
     * Smooth ray traced edges softened the shadows of lamps with rays. Soften shadow edges does that for every shadow, so whoever had
     * switched the one off or on has the other the same way. The old row stays in the file, unread.
     */
    static void softShadowEdges(JsonObject root) {
        JsonElement options = root.get("options");
        if (options != null && options.isJsonObject()) {
            copySwitch(options.getAsJsonObject(), "shadows.smooth_rays", "shadows.soften_edges");
        }
    }

    /**
     * Grid rays took the place of every shadow map. "Fully ray traced sun and moon" sent hardware rays for everything as
     * far as shadows reach, which is what Ray Traced does with "Grid rays first" and "Grid rays beyond hardware rays" off.
     * "Shadows to the edge of the land" is on for new players, but not over a Shadow distance the file already chose.
     * Smooth ray traced edges becomes Soften shadow edges, as it does in the builds with shadow maps.
     *
     * <p>Each part only fills in a row the file doesn't have yet: a file at schema 13 is that of a build with shadow maps,
     * which knows none of these rows, or that of a trial jar of grid rays, which has some of them or all. {@link ConfigFile}
     * runs it on a file at this schema as well, for a mode that was set to Realtime directly.
     */
    static void gridRays(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        JsonElement everywhere = values.get("shadows.sun_traced_everywhere");
        boolean wasEverywhere = everywhere != null && everywhere.isJsonPrimitive() && everywhere.getAsJsonPrimitive().isBoolean()
                && everywhere.getAsBoolean();
        if (wasEverywhere && !values.has("shadows.grid_first") && !values.has("shadows.grid_beyond_rays")) {
            values.addProperty("shadows.grid_first", false);
            values.addProperty("shadows.grid_beyond_rays", false);
        }
        if (values.has("shadows.reach") && !values.has("shadows.reach_render_distance")) {
            values.addProperty("shadows.reach_render_distance", false);
        }
        copySwitch(values, "shadows.smooth_rays", "shadows.soften_edges");
        gridMode(values);
        shadowEdges(values);
        torchShadowRows(values);
    }

    /** Takes out what only test builds wrote. The values of rows that a release had always stay. */
    static void dropNeverReleased(JsonObject root) {
        for (String part : new String[] {"options", "unreadable"}) {
            if (root.get(part) instanceof JsonObject values) {
                NEVER_RELEASED.forEach(values::remove);
            }
        }
    }

    /**
     * The five rows of "Torch shadow trials" in the torch shadow trial jars, which were all off, became rows of
     * their own that start where the trial ended: Torch shadow resolution at Half, Torches take turns half as often
     * and Misc torch optimizations on, Torch shadow culling at 32. A trial row a player had switched on carries
     * over, and one left as it came takes the new start. Only "Rays for the strongest torches only" can come to
     * something else than the new start: its 2 to 16 becomes the 8 or the 16 of Torch shadow culling, whichever is
     * not below it. The trial rows stay in the file, unread.
     *
     * <p>Torch shadow culling had a step All, which drew what 64 draws and is gone: a file that chose it has 64.
     */
    private static void torchShadowRows(JsonObject values) {
        if (isOn(values, "trials.torch.half_size") && !values.has("shadows.torch_resolution")) {
            values.addProperty("shadows.torch_resolution", "half");
        }
        if (isOn(values, "trials.torch.slower_turns") && !values.has("lights.torch_slower_turns")) {
            values.addProperty("lights.torch_slower_turns", true);
        }
        if ((isOn(values, "trials.torch.skip_unread") || isOn(values, "trials.torch.plants_keep"))
                && !values.has("lights.torch_misc_optimizations")) {
            values.addProperty("lights.torch_misc_optimizations", true);
        }
        JsonElement strongest = values.get("trials.torch.strongest");
        if (strongest != null && strongest.isJsonPrimitive() && strongest.getAsJsonPrimitive().isNumber()
                && strongest.getAsInt() > 0 && !values.has("lights.torch_shadow_culling")) {
            values.addProperty("lights.torch_shadow_culling", strongest.getAsInt() <= 8 ? "lamps_8" : "lamps_16");
        }
        JsonElement culling = values.get("lights.torch_shadow_culling");
        if (culling != null && culling.isJsonPrimitive() && culling.getAsString().equals("all")) {
            values.addProperty("lights.torch_shadow_culling", "lamps_64");
        }
    }

    /**
     * 2.2.0: rows that went into another one. Their own values stay in the file, unread; what changes is the row that is
     * left, and only where it would otherwise show something else than the player saw. World colours and the size of the
     * large textures need nothing, as they have the id of the row that counts more.
     *
     * <p>Not to be run twice on a file: the old values would undo what was chosen since.
     */
    static void mergedRows(JsonObject root) {
        JsonElement options = root.get("options");
        if (options == null || !options.isJsonObject()) {
            return;
        }
        JsonObject values = options.getAsJsonObject();
        sunbeamStrength(values);
        // Snow and frost come wherever it is cold and dust only after a sandstorm, so windows stay as they mostly were.
        if (isOff(values, "weather.glass_frost")) {
            values.addProperty("weather.glass", false);
        }
        // Every level had the whole density, which is as many times as much for the sky as there are levels.
        if (isOff(values, "sky.cloud_density_shared")) {
            float whole = number(values, "sky.cloud_density", 1.0F) * number(values, "sky.cloud_levels", 4);
            values.addProperty("sky.cloud_density", Math.min(2.0F, Math.round(whole * 20.0F) / 20.0F));
        }
    }

    /**
     * Sunbeam strength is that of the underwater ones as well, which have three quarters of it. A strength of 0 becomes that
     * kind of sunbeams switched off. The value of the row stays unless only the underwater ones were seen and it was never
     * changed: then it takes theirs.
     */
    private static void sunbeamStrength(JsonObject values) {
        float usual = 2.0F;
        float inAir = number(values, "lighting.sunbeam_strength", usual);
        float underWater = number(values, "lighting.underwater_sunbeam_strength", 1.5F);
        if (inAir == 0.0F) {
            values.addProperty("lighting.sunbeams", false);
        }
        if (underWater == 0.0F) {
            values.addProperty("lighting.underwater_sunbeams", false);
        }
        JsonElement mode = values.get("lighting.mode");
        // the second is how LiteLights' own file says it
        boolean isVanilla = mode != null && mode.isJsonPrimitive() && mode.getAsString().equals("vanilla") || isOff(values, "shadows.world_shadows");
        boolean onlyUnderWater = (isVanilla || isOff(values, "lighting.sunbeams")) && !isOff(values, "lighting.underwater_sunbeams");
        if (onlyUnderWater && (inAir == 0.0F || inAir == usual)) {
            float same = Math.round(underWater / LightworkOptions.UNDERWATER_SUNBEAM_SHARE * 10.0F) / 10.0F;
            values.addProperty("lighting.sunbeam_strength", Math.min(4.0F, same));
        }
    }

    private static boolean isOn(JsonObject values, String id) {
        JsonElement saved = values.get(id);
        return saved != null && saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isBoolean() && saved.getAsBoolean();
    }

    private static boolean isOff(JsonObject values, String id) {
        JsonElement saved = values.get(id);
        return saved != null && saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isBoolean() && !saved.getAsBoolean();
    }

    /** {@code usual} where the file has no number for it. */
    private static float number(JsonObject values, String id, float usual) {
        JsonElement saved = values.get(id);
        return saved != null && saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isNumber() ? saved.getAsFloat() : usual;
    }

    /**
     * Soften shadow edges was a switch: for a blur in the first trial builds of grid rays, then for edges from the ray
     * itself, and then a choice between the two. Edges from the ray are gone. A file with the switch on gets Blur,
     * which is also what new players get, one with it off gets Off, and one that chose From the ray gets Blur. Reuse
     * last frame sent a quarter of the rays in each frame, which is a row of
     * its own now: a file with it on keeps that.
     */
    private static void shadowEdges(JsonObject values) {
        JsonElement soften = values.get("shadows.soften_edges");
        if (soften != null && soften.isJsonPrimitive() && soften.getAsJsonPrimitive().isBoolean() && !values.has("shadows.edge_softening")) {
            values.addProperty("shadows.edge_softening", soften.getAsBoolean() ? "blur" : "off");
        }
        JsonElement edges = values.get("shadows.edge_softening");
        if (edges != null && edges.isJsonPrimitive() && edges.getAsString().equals("from_ray")) {
            values.addProperty("shadows.edge_softening", "blur");
        }
        JsonElement reuse = values.get("shadows.reuse_last_frame");
        if (reuse != null && reuse.isJsonPrimitive() && reuse.getAsJsonPrimitive().isBoolean() && reuse.getAsBoolean()
                && !values.has("shadows.refresh")) {
            values.addProperty("shadows.refresh", "quarter");
        }
    }

    /**
     * Realtime is the mode Grid with one more row. What it had over Grid, the sun's
     * and the moon's own light, is a row of Grid: on for a file that says Realtime, unless the file has the row already.
     */
    private static void gridMode(JsonObject values) {
        JsonElement mode = values.get("lighting.mode");
        if (mode == null || !mode.isJsonPrimitive() || !mode.getAsJsonPrimitive().isString()) {
            return;
        }
        String chosen = mode.getAsString();
        if (chosen.equals("realtime") || chosen.equals("realtime_plus")) {
            values.addProperty("lighting.mode", "grid");
            if (!values.has("lighting.grid_sunlight")) {
                values.addProperty("lighting.grid_sunlight", true);
            }
        }
    }

    /** Gives {@code to} the switch saved under {@code from}, unless {@code to} is already there. */
    private static void copySwitch(JsonObject values, String from, String to) {
        JsonElement saved = values.get(from);
        if (saved != null && saved.isJsonPrimitive() && saved.getAsJsonPrimitive().isBoolean() && !values.has(to)) {
            values.addProperty(to, saved.getAsBoolean());
        }
    }
}
