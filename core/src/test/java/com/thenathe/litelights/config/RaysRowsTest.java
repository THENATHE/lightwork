package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.thenathe.litelights.config.LightOptions.BouncedLight;
import com.thenathe.litelights.config.LightOptions.RaysPerShadow;
import com.thenathe.litelights.config.LightOptions.TracedSun;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.ReflectionKind;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The rows about rays can only be moved where they do something: away or greyed with a reason everywhere else. */
class RaysRowsTest {
    private enum Seen { AWAY, GREYED, USABLE }

    private static final RowState NO_RAYS = new RowState.Unavailable("no ray tracing");
    private static final List<String> PARTS = List.of(LightOptions.RAY_TRACING_FEATURE, LightOptions.TRACED_SUN_FEATURE,
        LightOptions.TRACED_MOBS_FEATURE, LightOptions.TRACED_BOUNCES_FEATURE);
    private static final List<Option<?>> OF_RAY_TRACED_MODE = List.of(LightOptions.RAYS, LightOptions.LIGHT_SIZE,
        LightOptions.MOBS_TRACED, LightOptions.TRACED_MOST, LightOptions.TRACED_DISTANCE, LightOptions.RAYS_AT_EDGES, LightOptions.SUN_RAYS_AT_EDGES);

    @TempDir
    static Path folder;

    private final Map<Option<?>, Boolean> wasBuilt = new LinkedHashMap<>();

    @BeforeAll
    static void loadOptions() {
        UnifiedConfig.loadOptions(folder);
    }

    /** Everything on that has rows for its rays. */
    @BeforeEach
    void chooseRaysEverywhere() throws ReflectiveOperationException {
        RequiredMod.pretend(id -> true);
        LiteLightsConfig.registry().resetAll();
        for (Option<?> option : List.of(LightOptions.RAYS, LightOptions.LIGHT_SIZE, LightOptions.MOBS_TRACED,
            LightOptions.BOUNCE_RAYS, LightOptions.BOUNCES)) {
            wasBuilt.put(option, (boolean) built().get(option));
            built().set(option, true);
        }
        LightOptions.RAYS.set(RaysPerShadow.RAYS_4);
        LightOptions.TRACED_SUN.set(TracedSun.RAY_TRACED);
        LightOptions.BOUNCE.set(BouncedLight.RAY_TRACED);
        LiteLightsOptions.REFLECTION_KIND.set(ReflectionKind.RAY_TRACED);
        LiteLightsOptions.SUNBEAM_QUALITY.set(SunbeamQuality.RAY_TRACED);
    }

    @AfterEach
    void putBack() throws ReflectiveOperationException {
        for (Map.Entry<Option<?>, Boolean> option : wasBuilt.entrySet()) {
            built().set(option.getKey(), option.getValue());
        }
        PARTS.forEach(part -> Feature.of(part).stateFrom(null));
        UnifiedConfig.putBack();
    }

    @ParameterizedTest
    @EnumSource(LightingMode.class)
    void withACardThatCanSendRays(LightingMode mode) {
        LiteLightsOptions.LIGHTING_MODE.set(mode);
        Seen inRayTraced = mode == LightingMode.RAY_TRACED ? Seen.USABLE : Seen.AWAY;
        OF_RAY_TRACED_MODE.forEach(row -> assertEquals(inRayTraced, seen(row), row.id()));
        assertEquals(inRayTraced, seen(LightOptions.TRACED_SUN));
        assertEquals(inRayTraced, seen(LiteLightsOptions.LAMP_SHAFTS));
        // these have rays of their own in every mode
        assertEquals(Seen.USABLE, seen(LightOptions.BOUNCE_RAYS));
        assertEquals(Seen.USABLE, seen(LightOptions.BOUNCES));
        assertEquals(Seen.USABLE, seen(LiteLightsOptions.REFLECTION_REACH));
    }

    @ParameterizedTest
    @EnumSource(LightingMode.class)
    void withACardThatCannot(LightingMode mode) {
        PARTS.forEach(part -> Feature.of(part).stateFrom(() -> NO_RAYS));
        LiteLightsOptions.LIGHTING_MODE.set(mode);
        Seen inRayTraced = mode == LightingMode.RAY_TRACED ? Seen.GREYED : Seen.AWAY;
        OF_RAY_TRACED_MODE.forEach(row -> assertEquals(inRayTraced, seen(row), row.id()));
        assertEquals(inRayTraced, seen(LiteLightsOptions.LAMP_SHAFTS));
        assertEquals(Seen.GREYED, seen(LiteLightsOptions.REFLECTION_REACH));
        // which of the other suns there is still counts, and light still bounces as with On
        assertEquals(mode == LightingMode.RAY_TRACED ? Seen.USABLE : Seen.AWAY, seen(LightOptions.TRACED_SUN));
        assertFalse(LightOptions.TRACED_SUN.choiceState(TracedSun.RAY_TRACED).editable());
        assertEquals(Seen.USABLE, seen(LightOptions.BOUNCE_RAYS));
        assertEquals(Seen.USABLE, seen(LightOptions.BOUNCES));
    }

    @Test
    void withNothingThatSendsRaysTheirRowsAreAway() {
        LightOptions.BOUNCE.set(BouncedLight.OFF);
        LiteLightsOptions.REFLECTION_KIND.reset();
        assertEquals(Seen.AWAY, seen(LightOptions.BOUNCE_RAYS));
        assertEquals(Seen.AWAY, seen(LightOptions.BOUNCES));
        assertEquals(Seen.AWAY, seen(LiteLightsOptions.REFLECTION_REACH));
    }

    /** With On there are rays for each block, which is what Ray Traced comes to without a card for it. */
    @Test
    void theLineUnderBounceRaysGoesByWhatIsReallyInUse() {
        assertEquals("litelights.detail.bounce_rays.spot", detailKey(LightOptions.BOUNCE_RAYS));
        Feature.of(LightOptions.TRACED_BOUNCES_FEATURE).stateFrom(() -> NO_RAYS);
        assertEquals("litelights.detail.bounce_rays.block", detailKey(LightOptions.BOUNCE_RAYS));
    }

    private static String detailKey(Option<?> option) {
        return ((TranslatableContents) option.detail().getContents()).getKey();
    }

    private static Seen seen(Option<?> row) {
        if (!row.active() || !row.shown()) {
            return Seen.AWAY;
        }
        return row.editable() ? Seen.USABLE : Seen.GREYED;
    }

    private static Field built() throws NoSuchFieldException {
        Field built = Option.class.getDeclaredField("built");
        built.setAccessible(true);
        return built;
    }
}
