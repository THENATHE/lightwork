package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.ReflectionKind;
import com.thenathe.litelights.config.ShadowSetup.Answers;
import com.thenathe.litelights.config.ShadowSetup.Distance;
import com.thenathe.litelights.config.ShadowSetup.Group;
import com.thenathe.litelights.config.ShadowSetup.Intensity;
import com.thenathe.litelights.config.ShadowSetup.Quality;
import com.thenathe.litelights.config.ShadowSetup.Row;
import com.thenathe.litelights.config.ShadowSetup.Type;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The tables of the shadows setup, what applying them changes, and which step the settings are at. */
class ShadowSetupTest {
    /** Rows that wait for the lamps' renderer, which there is none of in a unit test. */
    private static final List<Option<?>> LATE_ROWS = List.of(LightOptions.BOUNCE_RAYS, LightOptions.BOUNCES);

    @TempDir
    static Path folder;

    @BeforeAll
    static void loadOptions() {
        UnifiedConfig.loadOptions(folder);
    }

    @BeforeEach
    void everythingIsThere() {
        RequiredMod.pretend(id -> true);
        LATE_ROWS.forEach(option -> setBuilt(option, true));
        LiteLightsConfig.registry().resetAll();
    }

    @AfterEach
    void putBack() {
        LATE_ROWS.forEach(option -> setBuilt(option, false));
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(null);
        UnifiedConfig.putBack();
    }

    /** The game never takes this back, but the other tests want the rows as they were. */
    private static void setBuilt(Option<?> option, boolean isBuilt) {
        try {
            Field built = Option.class.getDeclaredField("built");
            built.setAccessible(true);
            built.setBoolean(option, isBuilt);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void everyLineNamesARowAndValuesItTakes() {
        for (Type type : Type.values()) {
            Set<String> seen = new HashSet<>(Set.of("lighting.mode", "general.enabled"));
            check(type, ShadowSetup.qualityRows(type), Quality.values().length, seen);
            check(type, ShadowSetup.intensityRows(type), Intensity.values().length, seen);
            check(type, ShadowSetup.distanceRows(type), Distance.values().length, seen);
        }
    }

    private static void check(Type type, List<Row> rows, int steps, Set<String> seen) {
        for (Row row : rows) {
            String where = type + ", " + row.optionId();
            Option<?> option = LiteLightsConfig.registry().get(row.optionId());
            assertNotNull(option, where + " is a setting");
            assertTrue(seen.add(row.optionId()), where + " is set once");
            assertTrue(row.values().size() >= steps, where + " has a value for every step");
            for (JsonElement value : row.values()) {
                if (value != null) {
                    assertTakes(option, value, where);
                }
            }
        }
    }

    private static <T> void assertTakes(Option<T> option, JsonElement value, String where) {
        T read = option.read(value);
        assertEquals(read, option.normalize(read), where + " takes " + value + " as it is");
        if (value.getAsJsonPrimitive().isNumber()) {
            assertEquals(value.getAsDouble(), option.write(read).getAsDouble(), 1.0e-6, where + " takes " + value + " as it is");
        }
    }

    @Test
    void everyStepIsAnotherOne() {
        for (Type type : Type.values()) {
            assertStepsDiffer(ShadowSetup.qualityRows(type), Quality.values().length, type + " quality");
            assertStepsDiffer(ShadowSetup.intensityRows(type), Intensity.values().length, type + " intensity");
            assertStepsDiffer(ShadowSetup.distanceRows(type), Distance.values().length, type + " distance");
        }
    }

    private static void assertStepsDiffer(List<Row> rows, int steps, String what) {
        Set<List<JsonElement>> seen = new HashSet<>();
        for (int step = 0; step < steps; step++) {
            List<JsonElement> values = new ArrayList<>();
            for (Row row : rows) {
                values.add(row.values().get(step));
            }
            assertTrue(seen.add(values), what + " " + step);
        }
    }

    @Test
    void normalIntensityLiesBetweenTheOthers() {
        for (Type type : Type.values()) {
            for (Row row : ShadowSetup.intensityRows(type)) {
                float normal = ((FloatOption) LiteLightsConfig.registry().get(row.optionId())).defaultValue();
                assertTrue(row.values().get(0).getAsFloat() < normal, type + ", " + row.optionId() + " is weaker on Subtle");
                assertTrue(row.values().get(0).getAsFloat() > 0, type + ", " + row.optionId() + " never switches anything off");
                assertTrue(row.values().get(2).getAsFloat() >= normal, type + ", " + row.optionId() + " isn't weaker on Strong");
            }
        }
    }

    /** These look like looks, but add work: lamps drawn one by one, and more rounds of light. */
    @Test
    void whatCostsSpeedIsNoIntensity() {
        for (Type type : Type.values()) {
            List<String> rows = ShadowSetup.intensityRows(type).stream().map(Row::optionId).toList();
            assertFalse(rows.contains("shadows.sun_brightness"));
            assertFalse(rows.contains("lighting.bounces"));
            for (String id : rows) {
                assertEquals(Cost.FREE, LiteLightsConfig.registry().get(id).cost(), id);
            }
        }
    }

    @Test
    void rayTracedLowHasAGridRayFirst() {
        ShadowSetup.apply(new Answers(Type.RAY_TRACED, Quality.LOW, Intensity.NORMAL, Distance.NORMAL));
        assertEquals(LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(LightOptions.TracedSun.RAY_TRACED, LightOptions.TRACED_SUN.get());
        assertTrue(LightingPlan.gridFirst(OptionValues.LIVE));
        assertFalse(LightOptions.GRID_ONLY.get());
        assertEquals(LightOptions.BouncedLight.OFF, LightOptions.BOUNCE.get());
    }

    @Test
    void reflectionsAreOnlyRayTracedAlongWithShadows() {
        for (Type type : Type.values()) {
            for (Quality quality : Quality.values()) {
                ShadowSetup.apply(new Answers(type, quality, Intensity.NORMAL, Distance.NORMAL));
                boolean hasRays = type == Type.RAY_TRACED && quality != Quality.LOW;
                boolean isOnScreen = type != Type.RAY_TRACED && quality.compareTo(Quality.HIGH) >= 0;
                ReflectionKind expected = hasRays ? ReflectionKind.RAY_TRACED : isOnScreen ? ReflectionKind.SCREEN_SPACE : ReflectionKind.CURRENT;
                assertEquals(expected, LiteLightsOptions.REFLECTION_KIND.get(), type + ", " + quality);
            }
        }
    }

    @Test
    void applyingSetsTheRowsOfTheAnswersAndNoOthers() {
        for (boolean isTuned : new boolean[] {false, true}) {
            for (Type type : Type.values()) {
                for (Quality quality : Quality.values()) {
                    for (Intensity intensity : Intensity.values()) {
                        for (Distance distance : Distance.values()) {
                            startFrom(isTuned);
                            assertAppliesExactly(new Answers(type, quality, intensity, distance));
                        }
                    }
                }
            }
        }
    }

    @Test
    void anOwnAnswerKeepsItsRows() {
        startFrom(true);
        Map<String, JsonElement> before = values();
        ShadowSetup.apply(new Answers(Type.REALTIME, null, null, Distance.FAR));
        Map<String, JsonElement> after = values();
        Set<String> moved = new HashSet<>(Set.of("lighting.mode", "lighting.grid_sunlight", "general.enabled"));
        ShadowSetup.distanceRows(Type.REALTIME).forEach(row -> moved.add(row.optionId()));
        before.forEach((id, value) -> assertTrue(moved.contains(id) || value.equals(after.get(id)), id + " is kept"));
        assertEquals(320, LiteLightsOptions.SHADOW_REACH.value());
    }

    private static void assertAppliesExactly(Answers answers) {
        Map<String, JsonElement> expected = values();
        boolean isGrid = answers.type() != Type.RAY_TRACED;
        expected.put("lighting.mode", LiteLightsOptions.LIGHTING_MODE.write(isGrid ? LightingMode.LITE : LightingMode.RAY_TRACED));
        if (isGrid) {
            expected.put("lighting.grid_sunlight", new JsonPrimitive(answers.type() == Type.REALTIME));
        }
        expected.put("general.enabled", new JsonPrimitive(true));
        expect(expected, ShadowSetup.qualityRows(answers.type()), answers.quality());
        expect(expected, ShadowSetup.intensityRows(answers.type()), answers.intensity());
        expect(expected, ShadowSetup.distanceRows(answers.type()), answers.distance());

        ShadowSetup.apply(answers);
        assertEquals(expected, values(), answers.toString());
        assertEquals(List.of(), ShadowSetup.changes(answers), answers + " has nothing left to change");
        assertEquals(answers, ShadowSetup.startingWith(answers.type()), "the setup finds its own answers again");
    }

    private static void expect(Map<String, JsonElement> expected, List<Row> rows, Enum<?> step) {
        for (Row row : rows) {
            Option<?> option = LiteLightsConfig.registry().get(row.optionId());
            JsonElement value = row.values().get(step.ordinal());
            expected.put(row.optionId(), value == null ? defaultOf(option) : rewritten(option, value));
        }
    }

    private static <T> JsonElement defaultOf(Option<T> option) {
        return option.write(option.defaultValue());
    }

    private static <T> JsonElement rewritten(Option<T> option, JsonElement value) {
        return option.write(option.read(value));
    }

    private static Map<String, JsonElement> values() {
        Map<String, JsonElement> values = new LinkedHashMap<>();
        LiteLightsConfig.registry().all().forEach(option -> values.put(option.id(), option.writeCurrent()));
        return values;
    }

    private static void startFrom(boolean isTuned) {
        LiteLightsConfig.registry().resetAll();
        if (isTuned) {
            LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
            LightOptions.ADDED_LIGHTS.set(false);
            LightOptions.TRACED_SUN.set(LightOptions.TracedSun.LITE);
            LightOptions.TORCH_SHADOWS.set(false);
            LightOptions.MOB_DISTANCE.set(16);
            LightOptions.FLICKER.set(0.5F);
            LightOptions.BRIGHTNESS.set(0.35F);
            LightOptions.SHINE.set(LightOptions.Shine.FULL);
            LiteLightsOptions.SUN_BRIGHTNESS.set(0.3F);
            LiteLightsOptions.SUNBEAMS.set(false);
            LiteLightsOptions.SHADOW_REACH.set(208);
            LiteLightsOptions.PARTICLE_DENSITY.set(LiteLightsOptions.ParticleDensity.SPARSE);
            LiteLightsOptions.CAUSTICS.set(false);
        }
    }

    @Test
    void whatLightworkComesWithIsLiteOnMedium() {
        // Shadows come as far as the land goes, which is none of the distances the setup has.
        assertEquals(new Answers(Type.LITE, Quality.MEDIUM, Intensity.NORMAL, null), ShadowSetup.startingWith(ShadowSetup.currentType()));
    }

    @Test
    void anotherTypeStartsAtItsUsualQuality() {
        LightOptions.MOST_LIGHTS.set(75);
        assertEquals(Quality.MEDIUM, ShadowSetup.startingWith(Type.REALTIME).quality());
        assertEquals(Quality.LOW, ShadowSetup.startingWith(Type.RAY_TRACED).quality());
        assertNull(ShadowSetup.startingWith(Type.LITE).quality(), "tuned by hand");
    }

    @Test
    void aTunedRowIsClosestToWhereItCameFrom() {
        for (Type type : Type.values()) {
            for (Quality quality : Quality.values()) {
                ShadowSetup.apply(new Answers(type, quality, Intensity.STRONG, Distance.FAR));
                LightOptions.MOST_LIGHTS.set(75);
                LightOptions.BRIGHTNESS.set(0.35F);
                LiteLightsOptions.SHADOW_REACH.set(400);
                assertEquals(new ShadowSetup.Match<>(quality, 1), ShadowSetup.matchingQuality(type));
                assertEquals(new ShadowSetup.Match<>(Intensity.STRONG, 1), ShadowSetup.matchingIntensity(type));
                assertEquals(new ShadowSetup.Match<>(Distance.FAR, 1), ShadowSetup.matchingDistance(type));
                assertEquals(new Answers(type, null, null, null), ShadowSetup.startingWith(type));
            }
        }
    }

    @Test
    void vanillaLightIsNoTypeOfItsOwn() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.VANILLA);
        assertNull(ShadowSetup.currentType());
    }

    @Test
    void rayTracedIsLeftOutWithItsReasonWhereItCannotRun() {
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(() -> new RowState.Unavailable("no rays"));
        assertFalse(ShadowSetup.isOffered(Type.RAY_TRACED));
        assertEquals(new RowState.Unavailable("no rays"), ShadowSetup.stateOf(Type.RAY_TRACED));
        assertTrue(ShadowSetup.isOffered(Type.LITE));
        assertTrue(ShadowSetup.isOffered(Type.REALTIME));

        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(() -> new RowState.Failed("it broke", () -> { }));
        assertFalse(ShadowSetup.isOffered(Type.RAY_TRACED));
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(() -> new RowState.RestartNeeded("after a restart"));
        assertTrue(ShadowSetup.isOffered(Type.RAY_TRACED));
    }

    @Test
    void withoutSodiumOnlyLiteIsOffered() {
        RequiredMod.pretend(id -> false);
        assertTrue(ShadowSetup.isOffered(Type.LITE));
        assertFalse(ShadowSetup.isOffered(Type.REALTIME));
        assertFalse(ShadowSetup.isOffered(Type.RAY_TRACED));

        ShadowSetup.apply(new Answers(Type.LITE, Quality.ULTRA, Intensity.NORMAL, Distance.NORMAL));
        assertFalse(LightOptions.MOST_LIGHTS.isChanged(), "rows that do nothing here stay as they are");
        assertEquals(Quality.ULTRA, ShadowSetup.startingWith(Type.LITE).quality(), "and don't count");
    }

    @Test
    void theSummaryCountsWhatChanges() {
        Answers asItIs = ShadowSetup.startingWith(Type.LITE);
        assertEquals(Map.of(), ShadowSetup.changesByGroup(asItIs));
        Map<Group, Integer> counts = ShadowSetup.changesByGroup(new Answers(Type.LITE, Quality.HIGH, Intensity.NORMAL, asItIs.distance()));
        assertEquals(new HashMap<>(Map.of(Group.BOUNCED_LIGHT, 1, Group.SUNBEAMS, 1, Group.REFLECTIONS, 1)), counts);
    }

    @Test
    void everyTextIsThere() {
        JsonObject english = UnifiedConfig.english();
        String prefix = "litelights.shadow_setup.";
        for (Type type : Type.values()) {
            assertText(english, prefix + "type." + EnumOption.storedName(type) + ".description");
            for (Quality quality : Quality.values()) {
                assertText(english, prefix + "quality." + EnumOption.storedName(quality));
                assertText(english, prefix + "quality." + EnumOption.storedName(type) + "." + EnumOption.storedName(quality) + ".description");
            }
        }
        for (Intensity intensity : Intensity.values()) {
            assertText(english, prefix + "intensity." + EnumOption.storedName(intensity));
            assertText(english, prefix + "intensity." + EnumOption.storedName(intensity) + ".description");
        }
        for (Distance distance : Distance.values()) {
            assertText(english, prefix + "distance." + EnumOption.storedName(distance));
        }
        for (Group group : Group.values()) {
            assertText(english, prefix + "group." + EnumOption.storedName(group));
        }
        assertTrue(english.get(prefix + "quality.ray_traced.low.description").getAsString().startsWith("Highly recommended, looks great"));
        assertEquals("User testing reports that distance doesn't have any meaningful effect on performance",
                english.get(prefix + "distance.ray_traced.note").getAsString());
    }

    private static void assertText(JsonObject english, String key) {
        assertTrue(english.has(key), key);
    }
}
