package com.thenathe.litelights.gui;

import com.thenathe.headroom.vulkan.SafeStart;
import com.thenathe.headroom.vulkan.StartWatch;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.ModuleSettings;
import com.thenathe.litelights.config.CustomRow;
import com.thenathe.litelights.config.DimensionOptions;
import com.thenathe.litelights.config.FormerVibrancy;
import com.thenathe.litelights.config.GradeTemplates;
import com.thenathe.litelights.config.LiteLightsConfig;
import com.thenathe.litelights.config.OptionRegistry;
import com.thenathe.litelights.config.LiteLightsOptions.GradeTime;
import com.thenathe.litelights.config.LiteLightsOptions.GradeSchedule;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.PageContent;
import com.thenathe.litelights.config.Pages;
import com.thenathe.litelights.config.SettingsLayout;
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

        Pages.placeSectionFirst(Pages.GENERAL, "former_vibrancy");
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
        Pages.contribute(Pages.GENERAL, BuiltInPages::formerVibrancy);
        Pages.contribute(Pages.GENERAL, BuiltInPages::gettingStarted);
        Pages.contribute(Pages.GENERAL, CompatibilityNotices::contribute);
        Pages.contribute(Pages.SKY, CloudRows::contribute);
        Pages.contribute(Pages.OPTIMIZATIONS, BuiltInPages::optimizations);
        Pages.contribute(Pages.COLOUR_GRADING, page -> page.section("grading").row(gradeTemplatePicker()).row(gradeTimePicker()));
        Pages.contribute(Pages.PARTICLES, page -> {
            page.section("particles").note(Component.translatable("litelights.note.nether_ambience"));
            page.section("recommended")
                    .recommendation(VISUALITY, Component.translatable("litelights.recommend.visuality"))
                    .recommendation(SUBTLE_EFFECTS, Component.translatable("litelights.recommend.subtle_effects"));
        });
        Pages.contribute(Pages.SHADOWS, page -> {
            if (SafeStart.isOn()) {
                page.section("light_and_shadows").note(Component.translatable("litelights.note.safe_start"));
            }
        });
        Pages.contribute(Pages.SHADOWS, page -> page.section("recommended")
                .recommendation(LAMBDYNAMICLIGHTS, Component.translatable("litelights.recommend.lambdynamiclights")));
        Pages.contribute(Pages.VEGETATION, page -> page.section("recommended")
                .recommendation(LAMBDABETTERGRASS, Component.translatable("litelights.recommend.lambdabettergrass")));
        Pages.contribute(Pages.DIMENSIONS, page -> {
            if (DimensionOptions.known().isEmpty()) {
                page.section("modded").note(Component.translatable("litelights.note.no_modded_dimensions"));
            }
        });
        // Credits for a whole page: a heart beside the page's first caption.
        PageModel.pageCredit(Pages.OVERLAYS, "litelights.credit.overlays");
        PageModel.pageCredit(ModuleSettings.FAR_TERRAIN_PAGE, "litelights.credit.far_terrain");
        Pages.contribute(Pages.OVERLAYS, page -> {
            page.section("recommended")
                    .recommendation(LAMBDABETTERGRASS, Component.translatable("litelights.recommend.lambdabettergrass"));
        });
        Pages.contribute(Pages.ABOUT, page -> {
            String version = FabricLoader.getInstance().getModContainer(LiteLightsClient.MOD_ID)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("?");
            page.note(Component.translatable("litelights.about.summary"))
                    .note(Component.translatable("litelights.about.version", version))
                    .card(Component.translatable("litelights.about.credits").withStyle(style -> style.withBold(true)),
                            Component.translatable("litelights.about.credits.description"),
                            Component.translatable("litelights.about.credits.button"), null, SettingsScreen::showCreditsOnOpenScreen);
            for (ModStatus.Group group : ModStatus.Group.values()) {
                String key = group.name().toLowerCase(Locale.ROOT);
                page.section("about_" + key, Component.translatable("litelights.about.group." + key), false)
                        .note(Component.translatable("litelights.about.group." + key + ".description"));
                for (ModStatus.Mod mod : ModStatus.inGroup(group)) {
                    String link = ModStatus.linkFor(mod);
                    page.card(ModStatus.heading(mod), ModStatus.credit(mod), Component.translatable(mod.whatKey()),
                            link == null ? null : Component.literal(ModStatus.site(link)), link, null);
                }
            }
            page.section("about_reset", Component.translatable("litelights.section.reset"), false)
                    .confirmedAction(Component.translatable("litelights.about.reset_all"),
                            Component.translatable("litelights.about.reset_all.description"),
                            Component.translatable("litelights.about.reset_all.button"), BuiltInPages::resetEverything);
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
            page.note(Component.translatable("litelights.safe_start.by_property", "-D" + SafeStart.PROPERTY + "=true"));
        } else if (watch.startsNormallyNext()) {
            page.note(Component.translatable("litelights.safe_start.normal_next"));
        } else {
            page.action(Component.translatable("litelights.safe_start.normal"), Component.translatable("litelights.safe_start.how"),
                    Component.translatable("litelights.safe_start.normal.button"), watch::startNormallyNext);
        }
    }

    /** For who had Vibrancy installed but switched off: its effects can be turned on, until that is done or dismissed. */
    private static void formerVibrancy(PageContent page) {
        if (!FormerVibrancy.isWaiting()) {
            return;
        }
        page.section("former_vibrancy")
                .action(Component.translatable("litelights.former_vibrancy.turn_on"),
                        Component.translatable("litelights.former_vibrancy.turn_on.description"),
                        Component.translatable("litelights.former_vibrancy.turn_on.button"), FormerVibrancy::turnOn)
                .action(Component.translatable("litelights.former_vibrancy.dismiss"),
                        Component.translatable("litelights.former_vibrancy.dismiss.description"),
                        Component.translatable("litelights.former_vibrancy.dismiss.button"), FormerVibrancy::dismiss);
    }

    private static void optimizations(PageContent page) {
        OptionRegistry registry = LiteLightsConfig.registry();
        page.note(Component.translatable("litelights.optimizations.summary"))
                .confirmedAction(Component.translatable("litelights.optimizations.recommended"),
                        Component.translatable("litelights.optimizations.recommended.description"),
                        Component.translatable("litelights.optimizations.recommended.button"),
                        () -> SettingsLayout.resetOptimizations(registry))
                .confirmedAction(Component.translatable("litelights.optimizations.all_off"),
                        Component.translatable("litelights.optimizations.all_off.description"),
                        Component.translatable("litelights.optimizations.all_off.button"),
                        () -> SettingsLayout.turnOffOptimizations(registry));
        page.section("measuring").note(Component.translatable("litelights.note.java_memory"));
    }

    /** A few lines for new players at the top of General: what LiteLights is, mods that go well with it, tips. */
    private static void gettingStarted(PageContent page) {
        page.section("getting_started")
                .note(Component.translatable("litelights.getting_started.summary"))
                .pageLink(Component.translatable("litelights.recommended_mods"),
                        Component.translatable("litelights.recommended_mods.description"),
                        ModStatus.recommendedInstalled(), Pages.ABOUT, "about_recommended")
                .note(Component.translatable("litelights.getting_started.tip.gpu"))
                .note(Component.translatable("litelights.getting_started.tip.preview"))
                .subScreen(Component.translatable("litelights.shadow_setup.row"),
                        Component.translatable("litelights.shadow_setup.row.description"),
                        Component.translatable("litelights.shadow_setup.row.button"), ShadowSetupScreen::new)
                .subScreen(Component.translatable("litelights.setup.again"),
                        Component.translatable("litelights.setup.again.description"),
                        Component.translatable("litelights.setup.again.button"), FirstSetupScreen::new);
    }

    /**
     * Fills the grade sliders from a template in one click: the four times of day when grading
     * goes by time of day, the whole-day set otherwise. It shows the template the sliders still
     * match, or "Your own" once any slider differs; nothing is locked or remembered.
     */
    private static CustomRow gradeTemplatePicker() {
        List<Component> names = new ArrayList<>();
        names.add(Component.translatable("litelights.grading.template.own"));
        for (GradeTemplates.Template template : GradeTemplates.ALL) {
            names.add(Component.translatable(template.translationKey()));
        }
        return CustomRow.choice(Component.translatable("litelights.grading.template"),
                        Component.translatable("litelights.grading.template.description"), 0, names,
                        () -> {
                            GradeTemplates.Template matching = GradeTemplates.matching(LiteLightsOptions.GRADE_SCHEDULE.get());
                            return matching == null ? 0 : GradeTemplates.ALL.indexOf(matching) + 1;
                        },
                        index -> {
                            if (index > 0) {
                                GradeTemplates.apply(GradeTemplates.ALL.get(index - 1), LiteLightsOptions.GRADE_SCHEDULE.get());
                            }
                        })
                .untracked()
                .state(() -> LiteLightsOptions.GRADE_SCHEDULE.feature().state())
                .enabledWhen(() -> LiteLightsOptions.GRADE_SCHEDULE.get() != GradeSchedule.OFF)
                .lockedTag("litelights.tag.grading_off");
    }

    /** Which time of day the grade sliders edit; only shown when grading is set per time of day. */
    private static CustomRow gradeTimePicker() {
        List<GradeTime> times = List.of(GradeTime.DAWN, GradeTime.MIDDAY, GradeTime.DUSK, GradeTime.NIGHT);
        List<Component> names = new ArrayList<>();
        for (GradeTime time : times) {
            names.add(Component.translatable("litelights.grading.time." + time.name().toLowerCase(Locale.ROOT)));
        }
        return CustomRow.choice(Component.translatable("litelights.grading.editing"),
                        Component.translatable("litelights.grading.editing.description"), 0, names,
                        () -> times.indexOf(LiteLightsOptions.editedGradeTime()),
                        index -> LiteLightsOptions.editGradeTime(times.get(index)))
                .untracked()
                .state(() -> LiteLightsOptions.GRADE_SCHEDULE.feature().state())
                .shownWhen(() -> LiteLightsOptions.GRADE_SCHEDULE.get() == GradeSchedule.BY_TIME_OF_DAY);
    }

    private static void resetEverything() {
        LiteLightsConfig.registry().resetAll();
        LiteLightsConfig.save();
    }

    static boolean installed(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }
}
