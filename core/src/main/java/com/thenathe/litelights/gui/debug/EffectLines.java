package com.thenathe.litelights.gui.debug;

import com.thenathe.headroom.vulkan.SafeStart;
import com.thenathe.litelights.api.LightReport;
import com.thenathe.litelights.config.LightOptions;
import com.thenathe.litelights.config.LightOptions.BouncedLight;
import com.thenathe.litelights.config.LightOptions.Relief;
import com.thenathe.litelights.config.LightOptions.Shine;
import com.thenathe.litelights.config.LightOptions.TracedSun;
import com.thenathe.litelights.config.LightingPlan;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.LiteLightsOptions.AntiAliasing;
import com.thenathe.litelights.config.LiteLightsOptions.Clouds;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import com.thenathe.litelights.config.LiteLightsOptions.ReflectionKind;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import com.thenathe.litelights.config.LiteLightsOptions.Upscaling;
import com.thenathe.litelights.config.Option;
import com.thenathe.litelights.config.OptionValues;
import com.thenathe.litelights.gui.debug.DrawnEffects.MirrorKind;
import com.thenathe.litelights.gui.debug.DrawnEffects.SunObstacle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * The lines about Lightwork's effects on the debug screen: whether each is on, and how it is really done. Where that isn't
 * what the settings ask for, a line ends with what they say and why it is different.
 */
final class EffectLines {
    record Line(Component name, Component value) {
    }

    private static final String TEXTS = "litelights.debug.";

    private final OptionValues chosen;
    private final DrawnEffects drawn;
    /** Null without Sodium. */
    private final @Nullable LightReport light;

    private EffectLines(OptionValues chosen, DrawnEffects drawn, @Nullable LightReport light) {
        this.chosen = chosen;
        this.drawn = drawn;
        this.light = light;
    }

    /** @param farTerrainChosen whether far terrain is turned on, or null without that module */
    static List<Line> of(OptionValues chosen, DrawnEffects drawn, @Nullable LightReport light, @Nullable Boolean farTerrainChosen) {
        EffectLines lines = new EffectLines(chosen, drawn, light);
        List<Line> all = new ArrayList<>();
        all.add(line(LiteLightsOptions.LIGHTING_MODE, lines.mode()));
        all.add(new Line(text("ray_tracing"), lines.rayTracing()));
        all.add(line(LightOptions.TRACED_SUN, lines.sunShadows()));
        all.add(line(LightOptions.TORCH_SHADOWS, lines.torchShadows()));
        all.add(line(LiteLightsOptions.MOB_SHADOWS, lines.mobShadows()));
        all.add(line(LightOptions.DYNAMIC_SHADOWS, lines.heldLights()));
        all.add(line(LightOptions.BOUNCE, lines.bouncedLight()));
        all.add(line(LiteLightsOptions.REFLECTION_KIND, lines.reflections()));
        all.add(line(LiteLightsOptions.SUNBEAMS, lines.sunbeams()));
        if (farTerrainChosen != null) {
            all.add(new Line(text("far_terrain"), lines.farTerrain(farTerrainChosen)));
        }
        all.add(new Line(text("surfaces_and_sky"), lines.surfacesAndSky()));
        all.add(new Line(text("picture"), lines.picture()));
        return all;
    }

    // ---- What the settings ask for -------------------------------------------------------------

    private boolean wantsRays() {
        return chosen.get(LiteLightsOptions.LIGHTING_MODE) == LightingMode.RAY_TRACED;
    }

    private boolean wantsTracedSun() {
        return wantsShadowRays() && chosen.get(LightOptions.TRACED_SUN) == TracedSun.RAY_TRACED;
    }

    /** Hardware rays for shadows, which "Grid rays for all shadows" takes away from Ray Traced. */
    private boolean wantsShadowRays() {
        return LightOptions.tracesShadows(chosen);
    }

    private boolean wantsTracedMobs() {
        return wantsShadowRays();
    }

    private boolean hasRays() {
        return light != null && light.rays().isThere();
    }

    /** With a sun in the settings that Lightwork's renderer has rays for, and something to send them through. */
    private boolean hasTracedSun() {
        return drawn.sun().rays() && light != null && light.rays().reachesSun();
    }

    /** Why there are no rays although something asks for them. */
    private String rayObstacle() {
        if (light == null || !drawn.hasSodium()) {
            return "needs_sodium";
        }
        return switch (light.rays().scene()) {
            case UNAVAILABLE -> "no_rays";
            case FAILED -> "rays_failed";
            case NONE, BUILDING, COMPLETE, MOBS_ONLY -> "starting";
        };
    }

    // ---- The lines -----------------------------------------------------------------------------

    private Component mode() {
        LightingMode wanted = LightingPlan.chosenMode(chosen);
        LightingMode shown = LightingPlan.mode(chosen);
        if (shown == LightingMode.RAY_TRACED && !hasRays()) {
            shown = LightingPlan.realtimeSun(chosen) ? LightingMode.REALTIME
                : LightingPlan.liteSun(chosen) ? LightingMode.LITE : LightingMode.VANILLA;
        }
        MutableComponent value = modeName(shown).copy();
        if (shown == wanted) {
            return value;
        }
        String obstacle = SafeStart.isOn() ? "safe_start" : wanted == LightingMode.RAY_TRACED ? rayObstacle() : "needs_sodium";
        return value.append(set(modeName(wanted), obstacle));
    }

    /** Grid is one mode in the settings, and here it says which of its two suns is drawn. */
    private static Component modeName(LightingMode mode) {
        return mode == LightingMode.REALTIME ? Component.translatable("litelights.shadow_setup.type.realtime")
            : LiteLightsOptions.LIGHTING_MODE.choiceLabel(mode);
    }

    private Component rayTracing() {
        if (light == null) {
            return offBecause("needs_sodium");
        }
        return switch (light.rays().scene()) {
            case NONE -> off().append(", ").append(text("ray_tracing.unused"));
            case UNAVAILABLE -> offBecause("no_rays");
            case FAILED -> offBecause("rays_failed");
            case BUILDING -> on(rayUsers(), text("ray_tracing.building"));
            case COMPLETE -> on(rayUsers());
            case MOBS_ONLY -> on(rayUsers(), text("ray_tracing.mobs_only"));
        };
    }

    private Component rayUsers() {
        List<Component> users = new ArrayList<>();
        if (hasTracedSun()) {
            users.add(text("sun"));
        }
        if (light.lamps().byRays()) {
            users.add(text("torches"));
        }
        if (light.mobsInSunByRays() && hasTracedSun() || light.mobsByLamps().byRays()) {
            users.add(text("mobs"));
        }
        if (light.bounce().traced()) {
            users.add(text("bounced_light"));
        }
        if (drawn.mirrors().kind() == MirrorKind.RAY_TRACED) {
            users.add(text("reflections"));
        }
        if (drawn.sunbeams().traced()) {
            users.add(text("sunbeams"));
        }
        return users.isEmpty() ? text("ray_tracing.unused") : text("ray_tracing.for", join(users));
    }

    private Component sunShadows() {
        DrawnEffects.Sun sun = drawn.sun();
        LightingMode mode = chosen.get(LiteLightsOptions.LIGHTING_MODE);
        if (mode == LightingMode.VANILLA || mode == LightingMode.RAY_TRACED && chosen.get(LightOptions.TRACED_SUN) == TracedSun.OFF) {
            return off();
        }
        Component wanted = mode == LightingMode.RAY_TRACED ? LightOptions.TRACED_SUN.choiceLabel(chosen.get(LightOptions.TRACED_SUN))
            : LiteLightsOptions.LIGHTING_MODE.choiceLabel(mode);
        boolean hasOwnMap = light != null && light.ownSkyLight();
        if (!sun.grid() && !hasTracedSun()) {
            // an End flash is all that is left of the sky's light then
            return hasOwnMap ? on(text("sun.end_flash")) : off(set(wanted, sunObstacle()));
        }

        List<Component> details = new ArrayList<>();
        details.add(sunMethod());
        if (sun.grid()) {
            details.add(text("sun.no_maps"));
            if (sun.softened()) {
                details.add(text("sun.softened"));
            }
        }
        if (hasOwnMap) {
            details.add(text("sun.own_map"));
        }
        MutableComponent value = on(details);
        if (wantsTracedSun() && !hasTracedSun()) {
            return value.append(set(wanted, light != null && light.rays().sunFailed() ? "rays_failed" : rayObstacle()));
        }
        return mode != LightingMode.LITE && !drawn.hasSodium() ? value.append(set(wanted, "needs_sodium")) : value;
    }

    /** Grid rays, hardware rays, or both: hardware rays near the camera and grid rays for the rest. */
    private Component sunMethod() {
        DrawnEffects.Sun sun = drawn.sun();
        List<Component> methods = new ArrayList<>();
        if (hasTracedSun()) {
            methods.add(text(LightingPlan.gridFirst(chosen) ? "sun.rays_after_grid" : "sun.rays", light.rays().sunReach()));
        }
        if (sun.grid()) {
            methods.add(text("sun.grid", Math.min(sun.reach(), sun.gridReach())));
        }
        return together(methods);
    }

    private String sunObstacle() {
        return switch (drawn.sun().obstacle()) {
            case NO_SUN -> "no_sun";
            case DIMENSION -> "dimension";
            case UNDERWATER -> "underwater";
            case FAILED -> "failed";
            case NONE -> "starting";
        };
    }

    private Component torchShadows() {
        boolean isWanted = LightOptions.TORCH_SHADOWS.effective(chosen);
        if (light == null) {
            return isWanted ? off(set(text("on"), "needs_sodium")) : off();
        }
        LightReport.Lamps lamps = light.lamps();
        if (!lamps.castShadows()) {
            return off();
        }
        List<Component> details = new ArrayList<>();
        details.add(method(lamps.byRays(), !lamps.byRays() || LightingPlan.gridFirst(chosen)));
        details.add(lamps.byRays() ? text("torches.lit_and_traced", lamps.lit(), lamps.traced()) : text("torches.lit", lamps.lit()));
        MutableComponent value = on(details);
        return wantsShadowRays() && !lamps.byRays() ? value.append(set(rayTraced(), rayObstacle())) : value;
    }

    private Component mobShadows() {
        MobShadows wanted = chosen.get(LiteLightsOptions.MOB_SHADOWS);
        if (wanted == MobShadows.OFF) {
            return off();
        }
        boolean isSunOn = drawn.mobBoxes() && LightingPlan.mobsInSun(chosen) && drawn.sun().grid() || light != null && light.mobsInSunByRays() && hasTracedSun();
        boolean areLampsOn = light != null && light.mobsByLamps().castShadows();
        String obstacle = mobObstacle(isSunOn, areLampsOn);
        if (!isSunOn && !areLampsOn) {
            return obstacle == null ? off() : off(set(LiteLightsOptions.MOB_SHADOWS.choiceLabel(wanted), obstacle));
        }

        boolean isSunByRays = isSunOn && light != null && light.mobsInSunByRays() && hasTracedSun();
        boolean areLampsByRays = areLampsOn && light.mobsByLamps().byRays();
        MutableComponent value = on(
            isSunOn ? text("mobs.sun", mobMethod(isSunByRays), blocks(drawn.mobReach())) : text("mobs.sun_off"),
            areLampsOn ? text("mobs.torches", mobMethod(areLampsByRays),
                blocks(light.mobsByLamps().distance())) : text("mobs.torches_off"));

        boolean lacksRays = wantsTracedMobs() && (areLampsOn && !areLampsByRays || isSunOn && hasTracedSun() && !isSunByRays);
        if (lacksRays) {
            boolean haveFailed = light != null && light.rays().mobsFailed();
            return value.append(set(rayTraced(), haveFailed ? "rays_failed" : rayObstacle()));
        }
        return obstacle == null ? value : value.append(set(LiteLightsOptions.MOB_SHADOWS.choiceLabel(wanted), obstacle));
    }

    /** Why mobs cast no shadows from one of the lights they are to, or null. */
    private @Nullable String mobObstacle(boolean isSunOn, boolean areLampsOn) {
        if (LightingPlan.mobsByTorches(chosen) && !areLampsOn) {
            return light == null ? "needs_sodium" : "no_torch_shadows";
        }
        if (LightingPlan.mobsInSun(chosen) && !isSunOn) {
            return !LightingPlan.anySun(chosen) ? "no_sun_shadows" : drawn.sun().grid() ? "failed" : sunObstacle();
        }
        return null;
    }

    private Component heldLights() {
        if (light == null) {
            return offBecause("needs_sodium");
        }
        LightReport.HeldLights held = light.heldLights();
        if (held.source() == LightReport.HeldLightSource.NOBODY) {
            return offBecause("needs_lamb");
        }
        Component source = text(held.source() == LightReport.HeldLightSource.LIGHTWORK ? "held.by_lightwork" : "held.by_lamb");
        MutableComponent value = held.castShadows()
            ? on(method(light.lamps().byRays(), !light.lamps().byRays()), text("held.count", held.casting()), source) : off().append(", ").append(source);
        if (held.heldBack()) {
            return value.append(set(text("held.by_lightwork"), "held_back"));
        }
        boolean isWanted = chosen.on(LightOptions.DYNAMIC_SHADOWS);
        return isWanted && !held.castShadows() ? value.append(set(text("on"), "no_torch_shadows")) : value;
    }

    private Component bouncedLight() {
        BouncedLight wanted = chosen.get(LightOptions.BOUNCE);
        if (wanted == BouncedLight.OFF) {
            return off();
        }
        Component label = LightOptions.BOUNCE.choiceLabel(wanted);
        if (light == null) {
            return off(set(label, "needs_sodium"));
        }
        LightReport.Bounce bounce = light.bounce();
        if (!bounce.drawn()) {
            return off(set(label, switch (bounce.problem()) {
                case NONE -> "starting";
                case OTHER_SHADER -> "other_shader";
                case FAILED -> "failed";
            }));
        }
        MutableComponent value = on(text(bounce.traced() ? "bounce.traced" : "bounce.volume"),
            text("bounce.rays", bounce.rays()), text("bounce.bounces", bounce.bounces()));
        return wanted == BouncedLight.RAY_TRACED && !bounce.traced() ? value.append(set(label, rayObstacle())) : value;
    }

    private Component reflections() {
        if (!chosen.on(LiteLightsOptions.WATER_MIRRORS) && !chosen.on(LiteLightsOptions.ICE_MIRRORS)) {
            return off();
        }
        ReflectionKind wanted = chosen.get(LiteLightsOptions.REFLECTION_KIND);
        Component label = LiteLightsOptions.REFLECTION_KIND.choiceLabel(wanted);
        DrawnEffects.Mirrors mirrors = drawn.mirrors();
        ReflectionKind shown = switch (mirrors.kind()) {
            case NONE -> null;
            case CURRENT -> ReflectionKind.CURRENT;
            case SCREEN_SPACE -> ReflectionKind.SCREEN_SPACE;
            case RAY_TRACED -> ReflectionKind.RAY_TRACED;
        };
        if (shown == null) {
            return off(set(label, mirrors.failed() ? "failed" : "dimension"));
        }
        List<Component> details = new ArrayList<>();
        details.add(LiteLightsOptions.REFLECTION_KIND.choiceLabel(shown));
        if (shown != ReflectionKind.CURRENT) {
            details.add(text(mirrors.onSmoothBlocks() ? "reflections.smooth_blocks" : "reflections.no_smooth_blocks"));
        }
        MutableComponent value = on(details);
        return shown == wanted ? value : value.append(set(label, mirrors.failed() ? "failed" : rayObstacle()));
    }

    private Component sunbeams() {
        DrawnEffects.Sunbeams beams = drawn.sunbeams();
        if (!beams.wanted() && !beams.lampShafts()) {
            return off();
        }
        SunbeamQuality wanted = LiteLightsOptions.SUNBEAM_QUALITY.effective(chosen);
        Component label = LiteLightsOptions.SUNBEAM_QUALITY.choiceLabel(wanted);
        if (beams.wanted() && !LightingPlan.anySun(chosen) && !beams.lampShafts()) {
            return off(set(text("on"), "no_sun_shadows"));
        }
        if (beams.failed() && !beams.traced()) {
            return off(set(text("on"), "failed"));
        }
        List<Component> details = new ArrayList<>();
        // without rays the choice for them is drawn as the best of the others
        boolean lacksRays = wanted == SunbeamQuality.RAY_TRACED && !beams.traced();
        details.add(lacksRays ? LiteLightsOptions.SUNBEAM_QUALITY.choiceLabel(SunbeamQuality.ULTRA) : label);
        if (beams.lampShafts()) {
            details.add(text("sunbeams.lamps"));
        }
        if (!beams.inView()) {
            details.add(text("sunbeams.none_in_view"));
        }
        MutableComponent value = on(details);
        if (lacksRays) {
            return value.append(set(label, !wantsRays() ? "needs_ray_traced" : beams.raysFailed() ? "failed" : rayObstacle()));
        }
        return value;
    }

    private Component farTerrain(boolean isChosen) {
        if (!isChosen) {
            return off();
        }
        return on(drawn.farDistance() > 0.0f ? text("far_terrain.drawn", blocks(Math.round(drawn.farDistance()))) : text("far_terrain.nothing"));
    }

    private Component surfacesAndSky() {
        return join(List.of(text("clouds", clouds()), text("shine", shine()), text("relief", relief())));
    }

    private Component clouds() {
        Clouds wanted = chosen.get(LiteLightsOptions.CLOUDS);
        Component label = LiteLightsOptions.CLOUDS.choiceLabel(wanted);
        return wanted == Clouds.OFF || drawn.cloudsDrawn() ? label : off(set(label, "none_here"));
    }

    private Component shine() {
        Shine wanted = chosen.get(LightOptions.SHINE);
        Component label = LightOptions.SHINE.choiceLabel(wanted);
        if (wanted == Shine.OFF) {
            return label;
        }
        if (light == null) {
            return off(set(label, "needs_sodium"));
        }
        boolean lacksFull = wanted == Shine.FULL && !light.surfaces().fullShine();
        return lacksFull ? LightOptions.SHINE.choiceLabel(Shine.SIMPLE).copy().append(set(label, "failed")) : label;
    }

    private Component relief() {
        Relief wanted = chosen.get(LightOptions.RELIEF);
        Component label = LightOptions.RELIEF.choiceLabel(wanted);
        if (wanted == Relief.OFF) {
            return label;
        }
        if (light == null) {
            return off(set(label, "needs_sodium"));
        }
        LightReport.Surfaces surfaces = light.surfaces();
        Relief shown = surfaces.deep() ? surfaces.sideLight() ? Relief.DEEP_SIDE_LIGHT : Relief.DEEP
            : surfaces.bumps() ? Relief.BUMPS : surfaces.sideLight() ? Relief.SIDE_LIGHT : Relief.OFF;
        if (shown == wanted) {
            boolean lacksEdges = surfaces.deep() && chosen.get(LightOptions.RELIEF_EDGES) && !surfaces.edges();
            return surfaces.edges() ? text("relief.edges", label)
                : lacksEdges ? label.copy().append(set(text("relief.edges", label), "failed")) : label;
        }
        boolean isOtherShader = light.bounce().problem() == LightReport.TerrainProblem.OTHER_SHADER;
        return LightOptions.RELIEF.choiceLabel(shown).copy().append(set(label, isOtherShader ? "other_shader" : "failed"));
    }

    private Component picture() {
        return join(List.of(text("upscaling", upscaling()), text("anti_aliasing", antiAliasing()), text("hdr", hdr())));
    }

    private Component upscaling() {
        Upscaling wanted = chosen.get(LiteLightsOptions.UPSCALING);
        Component label = LiteLightsOptions.UPSCALING.choiceLabel(wanted);
        DrawnEffects.Picture picture = drawn.picture();
        if (wanted == Upscaling.OFF) {
            return label;
        }
        int percent = Math.round(100.0f * picture.renderWidth() / Math.max(1, picture.windowWidth()));
        return text("upscaling.size", label, percent, picture.renderWidth(), picture.renderHeight());
    }

    private Component antiAliasing() {
        AntiAliasing wanted = chosen.get(LiteLightsOptions.ANTI_ALIASING);
        Component label = LiteLightsOptions.ANTI_ALIASING.choiceLabel(wanted);
        AntiAliasing shown = AntiAliasing.valueOf(drawn.picture().antiAliasing().name());
        if (shown == wanted) {
            return label;
        }
        boolean isByFsr = chosen.get(LiteLightsOptions.UPSCALING) == Upscaling.FSR3;
        return LiteLightsOptions.ANTI_ALIASING.choiceLabel(shown).copy().append(set(label, isByFsr ? "by_fsr3" : "failed"));
    }

    private Component hdr() {
        if (drawn.picture().hdr()) {
            return text("on");
        }
        return chosen.on(LiteLightsOptions.HDR) ? off(set(text("on"), "hdr")) : text("off");
    }

    // ---- How they are put together -------------------------------------------------------------

    private static Line line(Option<?> named, Component value) {
        return new Line(Component.translatable(named.labelKey()), value);
    }

    private static MutableComponent text(String key, Object... values) {
        return Component.translatable(TEXTS + key, values);
    }

    private static Component blocks(int count) {
        return Component.translatable("litelights.format.blocks", count);
    }

    private static Component rayTraced() {
        return LiteLightsOptions.LIGHTING_MODE.choiceLabel(LightingMode.RAY_TRACED);
    }

    /** What finds out where torches have shadows. */
    private static Component method(boolean byRays, boolean byGrid) {
        List<Component> methods = new ArrayList<>();
        if (byRays) {
            methods.add(text("rays"));
        }
        if (byGrid) {
            methods.add(text("grid_rays"));
        }
        return together(methods);
    }

    /** Hardware rays meet the mob as it is drawn; grid rays meet the box around it. */
    private static Component mobMethod(boolean byRays) {
        return text(byRays ? "rays" : "mobs.boxes");
    }

    private static MutableComponent on(Component... details) {
        return on(List.of(details));
    }

    private static MutableComponent on(List<Component> details) {
        return text("on").append(", ").append(join(details));
    }

    private static MutableComponent off() {
        return text("off");
    }

    /** With a note from {@link #set}. */
    private static MutableComponent off(Component note) {
        return off().append(note);
    }

    private static MutableComponent offBecause(String obstacle) {
        return off().append(", ").append(text("because." + obstacle));
    }

    /** What the settings say where that isn't what is drawn. */
    private static Component set(Component wanted, String obstacle) {
        MutableComponent note = text("set", wanted, text("because." + obstacle));
        return Component.literal(" ").append(note).withStyle(ChatFormatting.YELLOW);
    }

    private static MutableComponent join(List<Component> parts) {
        return joined(parts, ", ");
    }

    private static MutableComponent together(List<Component> methods) {
        return joined(methods, " + ");
    }

    private static MutableComponent joined(List<Component> parts, String separator) {
        MutableComponent all = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                all.append(separator);
            }
            all.append(parts.get(i));
        }
        return all;
    }
}
