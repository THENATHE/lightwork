package com.thenathe.lightwork.gui;

import com.thenathe.lightwork.engine.vulkan.SafeStart;
import com.thenathe.lightwork.engine.vulkan.StartWatch;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.ModuleSettings;
import com.thenathe.lightwork.config.CustomRow;
import com.thenathe.lightwork.config.DimensionOptions;
import com.thenathe.lightwork.config.FormerLighting;
import com.thenathe.lightwork.config.GradeTemplates;
import com.thenathe.lightwork.config.LightworkConfig;
import com.thenathe.lightwork.config.OptionRegistry;
import com.thenathe.lightwork.config.LightworkOptions.GradeTime;
import com.thenathe.lightwork.config.LightworkOptions.GradeSchedule;
import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.config.PageContent;
import com.thenathe.lightwork.config.Pages;
import com.thenathe.lightwork.config.SettingsLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

/** The rows of the built-in pages that aren't options: recommendations, notes, compatibility notices, About. */
final class BuiltInPages {
    static final String LAMBDYNAMICLIGHTS = "lambdynlights";
    static final String LAMBDABETTERGRASS = "lambdabettergrass";
    static final String VISUALITY = "visuality";
    static final String SUBTLE_EFFECTS = "subtle_effects";
    private static final String SAFE_START = "safe_start";

    private static boolean registered;

    private BuiltInPages() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        Pages.placeSectionFirst(Pages.GENERAL, "former_lighting");
        Pages.placeSectionFirst(Pages.GENERAL, SAFE_START);
        Pages.placeSectionFirst(Pages.GENERAL, "getting_started");
        // Each storm type's sub-heading carries the weather preview's icon for it.
        PageModel.subheadingIcon(Pages.WEATHER, "storm_fog/rain", Glyphs.RAIN);
        PageModel.subheadingIcon(Pages.WEATHER, "storm_fog/thunderstorm", Glyphs.STORM);
        PageModel.subheadingIcon(Pages.WEATHER, "storm_fog/snow", Glyphs.SNOW);
        PageModel.subheadingIcon(Pages.WEATHER, "storm_fog/blizzard", Glyphs.BLIZZARD);
        PageModel.subheadingIcon(Pages.WEATHER, "storm_fog/sandstorm", Glyphs.SANDSTORM);
        PageModel.subheadingIcon(Pages.WEATHER, "storm_fog/haboob", Glyphs.SAND_THUNDER);
        Pages.contribute(Pages.GENERAL, BuiltInPages::safeStart);
        Pages.contribute(Pages.GENERAL, BuiltInPages::formerLighting);
        Pages.contribute(Pages.GENERAL, BuiltInPages::gettingStarted);
        Pages.contribute(Pages.GENERAL, CompatibilityNotices::contribute);
        Pages.contribute(Pages.SKY, CloudRows::contribute);
        Pages.contribute(Pages.OPTIMIZATIONS, BuiltInPages::optimizations);
        Pages.contribute(Pages.COLOUR_GRADING, page -> page.section("grading").row(gradeTemplatePicker()).row(gradeTimePicker()));
        Pages.contribute(Pages.PARTICLES, page -> {
            page.section("particles").note(Component.translatable("lightwork.note.nether_ambience"));
            page.section("recommended")
                    .recommendation(VISUALITY, Component.translatable("lightwork.recommend.visuality"))
                    .recommendation(SUBTLE_EFFECTS, Component.translatable("lightwork.recommend.subtle_effects"));
        });
        Pages.contribute(Pages.SHADOWS, page -> {
            if (SafeStart.isOn()) {
                page.section("light_and_shadows").note(Component.translatable("lightwork.note.safe_start"));
            }
        });
        Pages.contribute(Pages.SHADOWS, page -> page.section("recommended")
                .recommendation(LAMBDYNAMICLIGHTS, Component.translatable("lightwork.recommend.lambdynamiclights")));
        Pages.contribute(Pages.VEGETATION, page -> page.section("recommended")
                .recommendation(LAMBDABETTERGRASS, Component.translatable("lightwork.recommend.lambdabettergrass")));
        Pages.contribute(Pages.DIMENSIONS, page -> {
            if (DimensionOptions.known().isEmpty()) {
                page.section("modded").note(Component.translatable("lightwork.note.no_modded_dimensions"));
            }
        });
        // Credits for a whole page: a heart beside the page's first caption.
        PageModel.pageCredit(Pages.OVERLAYS, "lightwork.credit.overlays");
        PageModel.pageCredit(ModuleSettings.FAR_TERRAIN_PAGE, "lightwork.credit.far_terrain");
        Pages.contribute(Pages.OVERLAYS, page -> {
            page.section("recommended")
                    .recommendation(LAMBDABETTERGRASS, Component.translatable("lightwork.recommend.lambdabettergrass"));
        });
        Pages.contribute(Pages.ABOUT, page -> {
            String version = FabricLoader.getInstance().getModContainer(LightworkClient.MOD_ID)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("?");
            page.note(Component.translatable("lightwork.about.summary"))
                    .note(Component.translatable("lightwork.about.version", version))
                    .card(Component.translatable("lightwork.about.credits").withStyle(style -> style.withBold(true)),
                            Component.translatable("lightwork.about.credits.description"),
                            Component.translatable("lightwork.about.credits.button"), null, SettingsScreen::showCreditsOnOpenScreen);
            for (ModStatus.Group group : ModStatus.Group.values()) {
                String key = group.name().toLowerCase(Locale.ROOT);
                page.section("about_" + key, Component.translatable("lightwork.about.group." + key), false)
                        .note(Component.translatable("lightwork.about.group." + key + ".description"));
                for (ModStatus.Mod mod : ModStatus.inGroup(group)) {
                    String link = ModStatus.linkFor(mod);
                    page.card(ModStatus.heading(mod), ModStatus.credit(mod), Component.translatable(mod.whatKey()),
                            link == null ? null : Component.literal(ModStatus.site(link)), link, null);
                }
            }
            page.section("about_reset", Component.translatable("lightwork.section.reset"), false)
                    .confirmedAction(Component.translatable("lightwork.about.reset_all"),
                            Component.translatable("lightwork.about.reset_all.description"),
                            Component.translatable("lightwork.about.reset_all.button"), BuiltInPages::resetEverything);
        });
    }

    /** In a safe start, why it is one, and the button for a normal one, which one asked for with a switch of Java's doesn't need. */
    private static void safeStart(PageContent page) {
        if (!SafeStart.isOn()) {
            return;
        }
        StartWatch watch = SafeStart.watch();
        page.section(SAFE_START);
        if (watch == null) {
            page.note(Component.translatable("lightwork.safe_start.by_property", "-D" + SafeStart.PROPERTY + "=true"));
        } else if (watch.startsNormallyNext()) {
            page.note(Component.translatable("lightwork.safe_start.normal_next"));
        } else {
            page.action(Component.translatable("lightwork.safe_start.normal"), Component.translatable("lightwork.safe_start.how"),
                    Component.translatable("lightwork.safe_start.normal.button"), watch::startNormallyNext);
        }
    }

    /** For who had the lighting module installed but switched off: its effects can be turned on, until that is done or dismissed. */
    private static void formerLighting(PageContent page) {
        if (!FormerLighting.isWaiting()) {
            return;
        }
        page.section("former_lighting")
                .action(Component.translatable("lightwork.former_lighting.turn_on"),
                        Component.translatable("lightwork.former_lighting.turn_on.description"),
                        Component.translatable("lightwork.former_lighting.turn_on.button"), FormerLighting::turnOn)
                .action(Component.translatable("lightwork.former_lighting.dismiss"),
                        Component.translatable("lightwork.former_lighting.dismiss.description"),
                        Component.translatable("lightwork.former_lighting.dismiss.button"), FormerLighting::dismiss);
    }

    private static void optimizations(PageContent page) {
        OptionRegistry registry = LightworkConfig.registry();
        page.note(Component.translatable("lightwork.optimizations.summary"))
                .confirmedAction(Component.translatable("lightwork.optimizations.recommended"),
                        Component.translatable("lightwork.optimizations.recommended.description"),
                        Component.translatable("lightwork.optimizations.recommended.button"),
                        () -> SettingsLayout.resetOptimizations(registry))
                .confirmedAction(Component.translatable("lightwork.optimizations.all_off"),
                        Component.translatable("lightwork.optimizations.all_off.description"),
                        Component.translatable("lightwork.optimizations.all_off.button"),
                        () -> SettingsLayout.turnOffOptimizations(registry));
        page.section("measuring").note(Component.translatable("lightwork.note.java_memory"));
    }

    /** A few lines for new players at the top of General: what Lightwork is, mods that go well with it, tips. */
    private static void gettingStarted(PageContent page) {
        page.section("getting_started")
                .note(Component.translatable("lightwork.getting_started.summary"))
                .pageLink(Component.translatable("lightwork.recommended_mods"),
                        Component.translatable("lightwork.recommended_mods.description"),
                        ModStatus.recommendedInstalled(), Pages.ABOUT, "about_recommended")
                .note(Component.translatable("lightwork.getting_started.tip.gpu"))
                .note(Component.translatable("lightwork.getting_started.tip.preview"))
                .subScreen(Component.translatable("lightwork.shadow_setup.row"),
                        Component.translatable("lightwork.shadow_setup.row.description"),
                        Component.translatable("lightwork.shadow_setup.row.button"), ShadowSetupScreen::new)
                .subScreen(Component.translatable("lightwork.setup.again"),
                        Component.translatable("lightwork.setup.again.description"),
                        Component.translatable("lightwork.setup.again.button"), FirstSetupScreen::new);
    }

    /**
     * Fills the grade sliders from a template in one click: the four times of day when grading
     * goes by time of day, the whole-day set otherwise. It shows the template the sliders still
     * match, or "Your own" once any slider differs; nothing is locked or remembered.
     */
    private static CustomRow gradeTemplatePicker() {
        List<Component> names = new ArrayList<>();
        names.add(Component.translatable("lightwork.grading.template.own"));
        for (GradeTemplates.Template template : GradeTemplates.ALL) {
            names.add(Component.translatable(template.translationKey()));
        }
        return CustomRow.choice(Component.translatable("lightwork.grading.template"),
                        Component.translatable("lightwork.grading.template.description"), 0, names,
                        () -> {
                            GradeTemplates.Template matching = GradeTemplates.matching(LightworkOptions.GRADE_SCHEDULE.get());
                            return matching == null ? 0 : GradeTemplates.ALL.indexOf(matching) + 1;
                        },
                        index -> {
                            if (index > 0) {
                                GradeTemplates.apply(GradeTemplates.ALL.get(index - 1), LightworkOptions.GRADE_SCHEDULE.get());
                            }
                        })
                .untracked()
                .state(() -> LightworkOptions.GRADE_SCHEDULE.feature().state())
                .enabledWhen(() -> LightworkOptions.GRADE_SCHEDULE.get() != GradeSchedule.OFF)
                .lockedTag("lightwork.tag.grading_off");
    }

    /** Which time of day the grade sliders edit; only shown when grading is set per time of day. */
    private static CustomRow gradeTimePicker() {
        List<GradeTime> times = List.of(GradeTime.DAWN, GradeTime.MIDDAY, GradeTime.DUSK, GradeTime.NIGHT);
        List<Component> names = new ArrayList<>();
        for (GradeTime time : times) {
            names.add(Component.translatable("lightwork.grading.time." + time.name().toLowerCase(Locale.ROOT)));
        }
        return CustomRow.choice(Component.translatable("lightwork.grading.editing"),
                        Component.translatable("lightwork.grading.editing.description"), 0, names,
                        () -> times.indexOf(LightworkOptions.editedGradeTime()),
                        index -> LightworkOptions.editGradeTime(times.get(index)))
                .untracked()
                .state(() -> LightworkOptions.GRADE_SCHEDULE.feature().state())
                .shownWhen(() -> LightworkOptions.GRADE_SCHEDULE.get() == GradeSchedule.BY_TIME_OF_DAY);
    }

    private static void resetEverything() {
        LightworkConfig.registry().resetAll();
        LightworkConfig.save();
    }

    static boolean installed(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }
}
