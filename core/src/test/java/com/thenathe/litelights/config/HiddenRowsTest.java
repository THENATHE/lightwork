package com.thenathe.litelights.config;

import com.thenathe.litelights.gui.PageModel;
import com.thenathe.litelights.gui.RowValue;
import com.thenathe.litelights.render.modules.ModuleRows;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rows locked by another setting are left off their page (hidden-rows-117): the cloud rows follow
 * the Clouds choice, search still finds a locked row, a section left empty goes with its heading,
 * and a hidden row keeps its value, its changed state and its reset. Since 1.3.7 (generalpass-137)
 * a row whose main switch is off, or whose condition on other settings fails, goes too; search
 * names what to change, and no row can be hidden for good.
 */
class HiddenRowsTest {
    private static final String TEST_PAGE = "hidden_rows_test";
    private static final boolean[] UNLOCKED = {false};

    @TempDir
    static Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(folder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
        Pages.contribute(TEST_PAGE, page -> page
                .section("main", Component.literal("Main"), false)
                .row(CustomRow.toggle(Component.literal("Master"), Component.literal(""), true, () -> 1, value -> { }))
                .section("locked_only", Component.literal("Locked only"), false)
                .row(CustomRow.toggle(Component.literal("Needs the other setting"), Component.literal(""), true, () -> 1, value -> { })
                        .enabledWhen(() -> UNLOCKED[0]).lockedTag("litelights.tag.clouds_off")));
    }

    @AfterEach
    void putCloudsBack() {
        LiteLightsOptions.CLOUDS.reset();
        LiteLightsOptions.CLOUD_REACH.reset();
        LiteLightsOptions.HALO.reset();
        LiteLightsOptions.HALO_STRENGTH.reset();
        LiteLightsOptions.SUNBEAMS.reset();
        LiteLightsOptions.UNDERWATER_SUNBEAMS.reset();
        LiteLightsOptions.PARTICLE_DENSITY.reset();
        UNLOCKED[0] = false;
    }

    @Test
    void aRowUnderASwitchThatIsOffIsOffThePageAndSearchNamesTheSwitch() {
        LiteLightsOptions.HALO_STRENGTH.set(1.5F);
        LiteLightsOptions.HALO.set(false);
        assertFalse(onPage(LiteLightsOptions.HALO_STRENGTH), "Bloom strength goes with Bloom off");
        assertTrue(onPage(LiteLightsOptions.HALO), "the switch itself stays");
        Component reason = RowValue.of(LiteLightsOptions.HALO_STRENGTH).lockedTag();
        assertEquals("litelights.tag.needs", key(reason));
        assertEquals(LiteLightsOptions.HALO.labelKey(), key((Component) ((TranslatableContents) reason.getContents()).getArgs()[0]));
        assertEquals(1.5F, (float) LiteLightsOptions.HALO_STRENGTH.get(), "its value is kept");
        LiteLightsOptions.HALO.set(true);
        assertTrue(onPage(LiteLightsOptions.HALO_STRENGTH), "back at once");
        assertEquals(1.5F, (float) LiteLightsOptions.HALO_STRENGTH.get());
    }

    @Test
    void theStrengthOfSunbeamsStaysWhileAnyOfThemAreOn() {
        LiteLightsOptions.SUNBEAMS.set(false);
        assertTrue(onPage(LiteLightsOptions.SUNBEAM_STRENGTH), "the underwater ones go by it as well");
        LiteLightsOptions.UNDERWATER_SUNBEAMS.set(false);
        assertFalse(onPage(LiteLightsOptions.SUNBEAM_STRENGTH));
        assertEquals("litelights.tag.depends", key(RowValue.of(LiteLightsOptions.SUNBEAM_STRENGTH).lockedTag()));
        LiteLightsOptions.SUNBEAMS.set(true);
        assertTrue(onPage(LiteLightsOptions.SUNBEAM_STRENGTH));
    }

    @Test
    void aRowWhoseConditionFailsSaysWhatItDependsOn() {
        LiteLightsOptions.PARTICLE_DENSITY.set(LiteLightsOptions.ParticleDensity.OFF);
        assertFalse(onPage(LiteLightsOptions.DUST_ABOVE_GROUND), "the dust rows go with particles off");
        Component reason = RowValue.of(LiteLightsOptions.DUST_ABOVE_GROUND).lockedTag();
        assertEquals("litelights.tag.depends", key(reason));
        assertTrue(reason.toString().contains(LiteLightsOptions.PARTICLE_DENSITY.labelKey()), "it names the Particles row: " + reason);
        LiteLightsOptions.PARTICLE_DENSITY.reset();
        assertTrue(onPage(LiteLightsOptions.DUST_ABOVE_GROUND));
    }

    /**
     * No row can be hidden for good: what hides a row is other rows, never itself, so following
     * them up always ends at rows nothing hides, and every page keeps at least one of those.
     */
    @Test
    void everyHiddenRowCanBeBroughtBack() {
        ModuleRows.declareFarTerrain();
        Map<Option<?>, Set<Option<?>>> graph = new HashMap<>();
        for (Option<?> option : LiteLightsConfig.registry().all()) {
            graph.put(option, option.dependencies());
        }
        Set<Option<?>> done = new HashSet<>();
        for (Option<?> option : graph.keySet()) {
            assertAcyclic(graph, option, new ArrayList<>(), done);
        }
        Map<String, Boolean> pageHasRoot = new HashMap<>();
        for (Option<?> option : LiteLightsConfig.registry().all()) {
            boolean root = option.dependencies().isEmpty() && option.lockedTagKey() == null && option.shown();
            pageHasRoot.merge(option.page(), root, Boolean::logicalOr);
        }
        pageHasRoot.forEach((page, hasRoot) -> assertTrue(hasRoot, page + " has no row that always stays on it"));
    }

    private static void assertAcyclic(Map<Option<?>, Set<Option<?>>> graph, Option<?> option, List<Option<?>> path, Set<Option<?>> done) {
        if (done.contains(option)) {
            return;
        }
        assertFalse(path.contains(option), "rows hide each other: " + path.stream().map(Option::id).toList() + " -> " + option.id());
        path.add(option);
        for (Option<?> dependency : graph.getOrDefault(option, Set.of())) {
            assertAcyclic(graph, dependency, path, done);
        }
        path.remove(path.size() - 1);
        done.add(option);
    }

    private static String key(Component component) {
        return component != null && component.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : null;
    }

    @Test
    void theCloudRowsFollowTheCloudsChoice() {
        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.FANCY);
        assertTrue(onPage(LiteLightsOptions.CLOUD_LAYERS), "Flat and Fancy keep Cloud layers");
        for (Option<?> layeredOnly : List.of(LiteLightsOptions.CLOUD_REACH, LiteLightsOptions.CLOUD_SHADOWS, LiteLightsOptions.CLOUD_LEVELS, LiteLightsOptions.CLOUD_DENSITY,
                LiteLightsOptions.CLOUD_LARGEST, LiteLightsOptions.CLOUD_SIZE_VARIATION, LiteLightsOptions.CLOUD_TALL,
                LiteLightsOptions.CLOUD_CLEAR_PATCHES, LiteLightsOptions.CLOUD_DETAIL, LiteLightsOptions.CLOUD_CLIMATE,
                LiteLightsOptions.CLOUD_CLEAR_NIGHTS)) {
            assertFalse(onPage(layeredOnly), layeredOnly.id() + " is off the page under Fancy");
        }
        assertTrue(onPage(LiteLightsOptions.CLOUD_HEIGHT));
        assertTrue(onPage(LiteLightsOptions.CLOUD_OPACITY), "every kind of cloud has an opacity");
        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.LAYERED);
        for (Option<?> shown : List.of(LiteLightsOptions.CLOUD_REACH, LiteLightsOptions.CLOUD_SHADOWS, LiteLightsOptions.CLOUD_LEVELS,
                LiteLightsOptions.CLOUD_HEIGHT, LiteLightsOptions.CLOUD_DENSITY,
                LiteLightsOptions.CLOUD_LARGEST, LiteLightsOptions.CLOUD_SIZE_VARIATION, LiteLightsOptions.CLOUD_TALL,
                LiteLightsOptions.CLOUD_CLEAR_PATCHES, LiteLightsOptions.CLOUD_DETAIL, LiteLightsOptions.CLOUD_CLIMATE,
                LiteLightsOptions.CLOUD_CLEAR_NIGHTS)) {
            assertTrue(onPage(shown), shown.id() + " shows with the Layered clouds");
        }
        assertFalse(onPage(LiteLightsOptions.CLOUD_LAYERS), "Layered clouds have levels, not Fancy's layers");
        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.OFF);
        assertFalse(onPage(LiteLightsOptions.CLOUD_HEIGHT), "Cloud height goes with the clouds off");
        assertFalse(onPage(LiteLightsOptions.CLOUD_OPACITY), "and so does Cloud opacity");
        assertTrue(onPage(LiteLightsOptions.CLOUDS), "the Clouds choice itself always stays");
    }

    @Test
    void aLockedRowIsOffThePageButSearchFindsItWithItsReason() {
        PageModel page = PageModel.build(TEST_PAGE);
        assertFalse(labels(page).contains("Needs the other setting"), "off the page while locked");
        List<PageModel.Entry> found = page.matches("needs the other", new HashSet<>());
        assertTrue(found.stream().anyMatch(entry -> entry instanceof PageModel.Setting setting
                && setting.value().label().getString().equals("Needs the other setting")
                && setting.value().lockedTag() != null), "search finds it, with its reason");
        UNLOCKED[0] = true;
        assertTrue(labels(page).contains("Needs the other setting"), "back on the page once unlocked");
    }

    @Test
    void aSectionLeftEmptyGoesWithItsHeading() {
        PageModel page = PageModel.build(TEST_PAGE);
        assertEquals(List.of("main"), sectionKeys(page), "the locked row's section is gone");
        assertEquals(2, page.sections().size(), "the model itself keeps both");
        UNLOCKED[0] = true;
        assertEquals(List.of("main", "locked_only"), sectionKeys(page), "it comes back with its row");
    }

    @Test
    void aHiddenRowKeepsItsValueAndStaysChangedAndResettable() {
        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.LAYERED);
        LiteLightsOptions.CLOUD_REACH.set(4096);
        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.FANCY);
        assertFalse(PageModel.onPage(RowValue.of(LiteLightsOptions.CLOUD_REACH)));
        assertEquals(4096, LiteLightsOptions.CLOUD_REACH.value(), "hidden, its value is kept");
        assertTrue(LiteLightsOptions.CLOUD_REACH.isChanged(), "and it still counts as changed (the title's count adds these up)");
        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.LAYERED);
        assertTrue(PageModel.onPage(RowValue.of(LiteLightsOptions.CLOUD_REACH)));
        assertEquals(4096, LiteLightsOptions.CLOUD_REACH.value(), "and is the same when it shows again");

        LiteLightsOptions.CLOUDS.set(LiteLightsOptions.Clouds.FANCY);
        LiteLightsConfig.registry().resetAll();
        assertEquals(LiteLightsOptions.CLOUD_REACH.defaultValue(), LiteLightsOptions.CLOUD_REACH.get(), "Reset all resets a hidden row too");
    }

    private static List<String> labels(PageModel page) {
        List<String> labels = new ArrayList<>();
        for (PageModel.Section section : page.shownSections()) {
            for (PageModel.Entry entry : section.entries()) {
                if (entry instanceof PageModel.Setting setting) {
                    labels.add(setting.value().label().getString());
                }
            }
        }
        return labels;
    }

    private static boolean onPage(Option<?> option) {
        return PageModel.onPage(RowValue.of(option));
    }

    private static List<String> sectionKeys(PageModel page) {
        return page.shownSections().stream().map(PageModel.Section::key).toList();
    }

}
