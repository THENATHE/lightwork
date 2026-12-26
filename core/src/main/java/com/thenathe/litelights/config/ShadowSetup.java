package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The shadows setup: a type of shadows, how much work goes into it, how strong it looks and how far it
 * reaches. Everything it sets is a row on the settings pages, and the tables below are the only place that
 * says which rows those are and what each answer sets them to.
 *
 * <p>Rows are named by id and values are written as in the settings file. To add one, give it a line in the
 * table it belongs to: {@link #quality} for whatever costs time or memory, {@link #INTENSITY} for what only
 * changes the look. A new kind of effect gets a {@link Group} of its own. ShadowSetupTest checks every line.
 */
public final class ShadowSetup {
    /** The types on offer, by the names of the choices of {@link LiteLightsOptions#LIGHTING_MODE}. */
    public enum Type { LITE, REALTIME, RAY_TRACED }

    public enum Quality { LOW, MEDIUM, HIGH, ULTRA }

    public enum Intensity { SUBTLE, NORMAL, STRONG }

    /**
     * In blocks. The rows for mobs and for ray traced lamps are a third and a quarter of the shadow distance, as they
     * are by default. Mobs' shadows from the sun go that far up to 64 blocks, and those from lamps half as far.
     */
    public enum Distance {
        NEAR(96, 32, 24), NORMAL(192, 64, 48), FAR(320, 104, 80), VERY_FAR(512, 168, 128);

        private final int shadows;
        private final int mobs;
        private final int tracedLamps;

        Distance(int shadows, int mobs, int tracedLamps) {
            this.shadows = shadows;
            this.mobs = mobs;
            this.tracedLamps = tracedLamps;
        }

        public int blocks() {
            return shadows;
        }

        public int mobBlocksInSun() {
            return Math.min(mobs, LightingPlan.LONGEST_SUN_MOB_DISTANCE);
        }

        public int mobBlocksByLamps() {
            return LightingPlan.halfDistance(mobs);
        }

        public int tracedLampBlocks() {
            return tracedLamps;
        }
    }

    /** What a row is about, for the summary. */
    public enum Group { SHADOWS, LAMPS, BOUNCED_LIGHT, SUNBEAMS, REFLECTIONS }

    /** The answers. One that is null leaves its rows as they are. */
    public record Answers(Type type, @Nullable Quality quality, @Nullable Intensity intensity, @Nullable Distance distance) {
    }

    /** A row and its value for each step, null for the row's own default. */
    record Row(Group group, String optionId, List<@Nullable JsonElement> values) {
    }

    /** A row that the answers move. */
    public record Change(Group group, Option<?> option, @Nullable JsonElement value) {
    }

    /** The step whose rows are closest to the settings, and how many of them are at something else. */
    public record Match<S>(S step, int differences) {
        public boolean isExact() {
            return differences == 0;
        }
    }

    private static final String MODE = "lighting.mode";
    private static final Object DEFAULT = null;

    /** For every answer: without this switch neither lamps, nor bounced light, nor Realtime and Ray Traced are drawn. */
    private static final Row ADDED_LIGHTS = same(Group.SHADOWS, "general.enabled", true);

    private static final Map<Type, List<Row>> QUALITY = Map.of(
            //                                                               Low               Medium         High           Ultra
            Type.LITE, List.of(
                    // Medium is what Lightwork comes with: Automatic, or Sharpest on an integrated graphics card.
                    quality(Group.SHADOWS, "shadows.detail",                 "fast",           DEFAULT,       "pixel_accurate", "ultra"),
                    quality(Group.SHADOWS, "shadows.glide",                  true,             true,          true,          true),
                    quality(Group.SHADOWS, "shadows.far",                    "screen_space",   "advanced",    "advanced",    "advanced"),
                    quality(Group.SHADOWS, "shadows.mobs",                   "sun_and_moon",   "all",         "all",         "all"),
                    quality(Group.SHADOWS, "shadows.chests",                 false,            true,          true,          true),
                    quality(Group.LAMPS, "lights.torch_shadows",             false,            true,          true,          true),
                    quality(Group.LAMPS, "lights.most",                      100,              400,           400,           800),
                    quality(Group.LAMPS, "lights.redraws",                   4,                8,             8,             16),
                    quality(Group.LAMPS, "lights.moving_redraws",            2,                8,             8,             8),
                    quality(Group.LAMPS, "shadows.mob_torches",              8,                24,            24,            48),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounce",          "off",            "off",         "on",          "on"),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounce_rays",     1.0,              1.0,           1.0,           2.0),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounces",         "automatic",      "automatic",   "automatic",   4),
                    quality(Group.SUNBEAMS, "lighting.sunbeam_quality",      "low",            "medium",      "high",        "ultra"),
                    // Medium is what Lightwork comes with, whose reflections stay as they were.
                    quality(Group.REFLECTIONS, "water.reflection_kind",      "current",        "current",     "screen_space", "screen_space"),
                    quality(Group.REFLECTIONS, "water.mirror_detail",        "balanced",       "balanced",    "balanced",    "fine")),
            Type.REALTIME, List.of(
                    // Medium is what Lightwork comes with: Automatic, or Sharpest on an integrated graphics card.
                    quality(Group.SHADOWS, "shadows.detail",                 "fast",           DEFAULT,       "pixel_accurate", "ultra"),
                    // Gliding costs the least and moves the most evenly; drawing the map more often only makes edges jump by a texel.
                    quality(Group.SHADOWS, "shadows.realtime_updates",       "gliding",        "gliding",     "gliding",     "gliding"),
                    quality(Group.SHADOWS, "shadows.far",                    "screen_space",   "advanced",    "advanced",    "advanced"),
                    quality(Group.SHADOWS, "shadows.mobs",                   "sun_and_moon",   "all",         "all",         "all"),
                    quality(Group.SHADOWS, "shadows.chests",                 false,            true,          true,          true),
                    quality(Group.LAMPS, "lights.torch_shadows",             true,             true,          true,          true),
                    quality(Group.LAMPS, "lights.most",                      100,              400,           400,           800),
                    quality(Group.LAMPS, "lights.redraws",                   4,                8,             8,             16),
                    quality(Group.LAMPS, "lights.moving_redraws",            2,                8,             8,             8),
                    quality(Group.LAMPS, "shadows.mob_torches",              8,                24,            24,            48),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounce",          "off",            "off",         "on",          "on"),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounce_rays",     1.0,              1.0,           1.0,           2.0),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounces",         "automatic",      "automatic",   "automatic",   4),
                    quality(Group.SUNBEAMS, "lighting.sunbeam_quality",      "low",            "medium",      "high",        "ultra"),
                    // Medium is what Lightwork comes with, whose reflections stay as they were.
                    quality(Group.REFLECTIONS, "water.reflection_kind",      "current",        "current",     "screen_space", "screen_space"),
                    quality(Group.REFLECTIONS, "water.mirror_detail",        "balanced",       "balanced",    "balanced",    "fine")),
            // Low is what players are pointed to: one ray, everything else as it comes.
            Type.RAY_TRACED, List.of(
                    quality(Group.SHADOWS, "lighting.traced_sun",            "ray_traced",     "ray_traced",  "ray_traced",  "ray_traced"),
                    quality(Group.SHADOWS, "shadows.rays",                   "rays_1",         "rays_1",      "rays_4",      "rays_8"),
                    quality(Group.SHADOWS, "shadows.mobs_traced",            "shadow_maps",    "ray_traced",  "ray_traced",  "ray_traced"),
                    quality(Group.SHADOWS, "shadows.sun_rays_at_edges",      false,            false,         false,         false),
                    quality(Group.SHADOWS, "shadows.detail",                 "sharpest",       "sharpest",    "sharpest",    "ultra"),
                    quality(Group.SHADOWS, "shadows.glide",                  true,             true,          true,          true),
                    quality(Group.SHADOWS, "shadows.far",                    "advanced",       "advanced",    "advanced",    "advanced"),
                    quality(Group.SHADOWS, "shadows.mobs",                   "all",            "all",         "all",         "all"),
                    quality(Group.SHADOWS, "shadows.chests",                 true,             true,          true,          true),
                    quality(Group.LAMPS, "shadows.traced_most",              32,               32,            64,            128),
                    quality(Group.LAMPS, "shadows.rays_at_edges",            true,             true,          true,          true),
                    quality(Group.LAMPS, "lights.most",                      400,              400,           400,           800),
                    quality(Group.LAMPS, "lights.redraws",                   8,                8,             8,             16),
                    quality(Group.LAMPS, "lights.moving_redraws",            8,                8,             8,             8),
                    quality(Group.LAMPS, "shadows.mob_torches",              24,               24,            24,            48),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounce",          "off",            "ray_traced",  "ray_traced",  "ray_traced"),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounce_rays",     1.0,              1.0,           1.0,           2.0),
                    quality(Group.BOUNCED_LIGHT, "lighting.bounces",         "automatic",      "automatic",   "automatic",   4),
                    quality(Group.SUNBEAMS, "lighting.sunbeam_quality",      "medium",         "medium",      "high",        "ray_traced"),
                    quality(Group.REFLECTIONS, "water.reflection_kind",      "current",        "ray_traced",  "ray_traced",  "ray_traced"),
                    quality(Group.REFLECTIONS, "water.mirror_detail",        "balanced",       "balanced",    "balanced",    "fine")));

    /**
     * Only factors that a shader multiplies with. Two rows that look like they belong here don't: Extra darkness has
     * lamps drawn one by one again, and every bounce is another round of work for the light and more memory.
     */
    private static final Map<Type, List<Row>> INTENSITY = Map.of(
            Type.LITE, List.of(
                    //                                                               Subtle    Normal     Strong
                    intensity(Group.SHADOWS, "shadows.darkness",                     0.7,      DEFAULT,   1.0),
                    intensity(Group.SHADOWS, "shadows.sunlight_colour",              0.6,      DEFAULT,   1.4),
                    intensity(Group.LAMPS, "lights.brightness",                      0.7,      DEFAULT,   1.3),
                    intensity(Group.BOUNCED_LIGHT, "lighting.bounce_strength",       0.6,      DEFAULT,   1.5),
                    intensity(Group.SUNBEAMS, "lighting.sunbeam_strength",           1.0,      DEFAULT,   3.0),
                    intensity(Group.REFLECTIONS, "water.mirror_strength",            0.7,      DEFAULT,   1.0)),
            Type.REALTIME, withSunlight(),
            Type.RAY_TRACED, withSunlight());

    private static final Map<Type, List<Row>> DISTANCE = Map.of(
            Type.LITE, forMaps(),
            Type.REALTIME, forMaps(),
            Type.RAY_TRACED, forRays());

    private ShadowSetup() {
    }

    /** Realtime and Ray Traced add sunlight of their own, which has a strength as well. */
    private static List<Row> withSunlight() {
        return List.of(
                //                                                               Subtle    Normal     Strong
                intensity(Group.SHADOWS, "shadows.darkness",                     0.7,      DEFAULT,   1.0),
                intensity(Group.SHADOWS, "shadows.sunlight_colour",              0.6,      DEFAULT,   1.4),
                intensity(Group.SHADOWS, "lights.sunlight_brightness",           0.7,      DEFAULT,   1.3),
                intensity(Group.LAMPS, "lights.brightness",                      0.7,      DEFAULT,   1.3),
                intensity(Group.BOUNCED_LIGHT, "lighting.bounce_strength",       0.6,      DEFAULT,   1.5),
                intensity(Group.SUNBEAMS, "lighting.sunbeam_strength",           1.0,      DEFAULT,   3.0),
                intensity(Group.REFLECTIONS, "water.mirror_strength",            0.7,      DEFAULT,   1.0));
    }

    private static List<Row> forMaps() {
        return List.of(
                row(Group.SHADOWS, "shadows.reach", Arrays.stream(Distance.values()).map(distance -> distance.shadows).toArray()),
                // A distance that was asked for is the one there is.
                same(Group.SHADOWS, "shadows.reach_render_distance", false),
                row(Group.SHADOWS, "shadows.mob_distance", Arrays.stream(Distance.values()).map(distance -> distance.mobs).toArray()),
                same(Group.LAMPS, "shadows.mob_distance_torches", "follow"));
    }

    private static List<Row> forRays() {
        List<Row> rows = new ArrayList<>(forMaps());
        rows.add(row(Group.LAMPS, "shadows.traced_distance", Arrays.stream(Distance.values()).map(distance -> distance.tracedLamps).toArray()));
        rows.add(row(Group.REFLECTIONS, "water.reflection_reach", 32, 64, 80, 80));
        return rows;
    }

    private static Row quality(Group group, String optionId, Object low, Object medium, Object high, Object ultra) {
        return row(group, optionId, low, medium, high, ultra);
    }

    private static Row intensity(Group group, String optionId, Object subtle, @Nullable Object normal, Object strong) {
        return row(group, optionId, subtle, normal, strong);
    }

    /** The same value whatever the step. */
    private static Row same(Group group, String optionId, Object value) {
        return row(group, optionId, value, value, value, value);
    }

    private static Row row(Group group, String optionId, @Nullable Object... values) {
        return new Row(group, optionId, Arrays.stream(values).map(ShadowSetup::written).toList());
    }

    private static @Nullable JsonElement written(@Nullable Object value) {
        return switch (value) {
            case null -> null;
            case Boolean isOn -> new JsonPrimitive(isOn);
            case Number number -> new JsonPrimitive(number);
            default -> new JsonPrimitive((String) value);
        };
    }

    static List<Row> qualityRows(Type type) {
        return QUALITY.get(type);
    }

    static List<Row> intensityRows(Type type) {
        return INTENSITY.get(type);
    }

    static List<Row> distanceRows(Type type) {
        return DISTANCE.get(type);
    }

    /** The type that is set now, or null while it is one the setup doesn't offer (Vanilla). */
    public static @Nullable Type currentType() {
        String mode = EnumOption.storedName(LiteLightsOptions.LIGHTING_MODE.get());
        return Arrays.stream(Type.values()).filter(type -> EnumOption.storedName(type).equals(mode)).findFirst().orElse(null);
    }

    /** Whether the type can be drawn here, and why not. */
    public static RowState stateOf(Type type) {
        RowState row = LiteLightsOptions.LIGHTING_MODE.state();
        return row.editable() ? LiteLightsOptions.LIGHTING_MODE.choiceState(LiteLightsOptions.LightingMode.valueOf(type.name())) : row;
    }

    public static boolean isOffered(Type type) {
        RowState state = stateOf(type);
        return state.editable() && !(state instanceof RowState.Failed);
    }

    public static Match<Quality> matchingQuality(Type type) {
        return match(Quality.values(), qualityRows(type));
    }

    public static Match<Intensity> matchingIntensity(Type type) {
        return match(Intensity.values(), intensityRows(type));
    }

    public static Match<Distance> matchingDistance(Type type) {
        return match(Distance.values(), distanceRows(type));
    }

    /**
     * What to start with for this type: the steps the settings are at, null where the player has settings of their
     * own. How much work another type takes says nothing about this one, which then starts at Medium, or for Ray
     * Traced at Low.
     */
    public static Answers startingWith(Type type) {
        Quality usual = type == Type.RAY_TRACED ? Quality.LOW : Quality.MEDIUM;
        return new Answers(type, type == currentType() ? stepOrOwn(matchingQuality(type)) : usual,
                stepOrOwn(matchingIntensity(type)), stepOrOwn(matchingDistance(type)));
    }

    private static <S> @Nullable S stepOrOwn(Match<S> match) {
        return match.isExact() ? match.step() : null;
    }

    private static <S extends Enum<S>> Match<S> match(S[] steps, List<Row> rows) {
        Match<S> closest = null;
        for (S step : steps) {
            int differences = (int) rows.stream().map(row -> change(row, step)).filter(change -> change != null && !isSet(change)).count();
            if (closest == null || differences < closest.differences()) {
                closest = new Match<>(step, differences);
            }
        }
        return closest;
    }

    /** The rows that would move, in the order they are set in. */
    public static List<Change> changes(Answers answers) {
        return planned(answers).stream().filter(change -> !isSet(change)).toList();
    }

    /** How many rows of each group would move, without the groups that stay as they are. */
    public static Map<Group, Integer> changesByGroup(Answers answers) {
        Map<Group, Integer> counts = new LinkedHashMap<>();
        for (Group group : Group.values()) {
            int count = (int) changes(answers).stream().filter(change -> change.group() == group).count();
            if (count > 0) {
                counts.put(group, count);
            }
        }
        return counts;
    }

    /** Sets the rows as the player's own choices and saves. */
    public static void apply(Answers answers) {
        for (Change change : planned(answers)) {
            LiteLightsConfig.registry().chooseStored(change.option(), change.value());
        }
        LiteLightsConfig.save();
    }

    /** The type first, as it decides about Torch shadows for as long as it is Ray Traced. */
    private static List<Change> planned(Answers answers) {
        List<Change> planned = new ArrayList<>();
        add(planned, List.of(same(Group.SHADOWS, MODE, EnumOption.storedName(answers.type())), ADDED_LIGHTS), answers.type());
        if (answers.quality() != null) {
            add(planned, qualityRows(answers.type()), answers.quality());
        }
        if (answers.intensity() != null) {
            add(planned, intensityRows(answers.type()), answers.intensity());
        }
        if (answers.distance() != null) {
            add(planned, distanceRows(answers.type()), answers.distance());
        }
        return planned;
    }

    private static void add(List<Change> planned, List<Row> rows, Enum<?> step) {
        for (Row row : rows) {
            Change change = change(row, step);
            if (change != null) {
                planned.add(change);
            }
        }
    }

    /** Null for a row that can't be set here, for want of a mod, the graphics card or because another mod does it. */
    private static @Nullable Change change(Row row, Enum<?> step) {
        Option<?> option = LiteLightsConfig.registry().get(row.optionId());
        JsonElement value = row.values().get(step.ordinal());
        return option != null && canTake(option, value) ? new Change(row.group(), option, value) : null;
    }

    private static boolean canTake(Option<?> option, @Nullable JsonElement value) {
        RowState state = option.state();
        if (!state.editable() && !(state instanceof RowState.Forced)) {
            return false;
        }
        return !(option instanceof EnumOption<?> choice) || value == null || canTakeChoice(choice, value);
    }

    private static <E extends Enum<E>> boolean canTakeChoice(EnumOption<E> option, JsonElement value) {
        return option.choiceState(option.read(value)).editable();
    }

    private static boolean isSet(Change change) {
        return change.value() == null ? !change.option().isChanged() : change.option().holds(change.value());
    }
}
