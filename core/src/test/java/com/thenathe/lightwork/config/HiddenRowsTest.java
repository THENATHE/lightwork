package com.thenathe.lightwork.config;

import com.thenathe.lightwork.gui.PageModel;
import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.lightwork.render.modules.ModuleRows;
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
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(folder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
        Pages.contribute(TEST_PAGE, page -> page
                .section("main", Component.literal("Main"), false)
                .row(CustomRow.toggle(Component.literal("Master"), Component.literal(""), true, () -> 1, value -> { }))
                .section("locked_only", Component.literal("Locked only"), false)
                .row(CustomRow.toggle(Component.literal("Needs the other setting"), Component.literal(""), true, () -> 1, value -> { })
                        .enabledWhen(() -> UNLOCKED[0]).lockedTag("lightwork.tag.clouds_off")));
    }

    @AfterEach
    void putCloudsBack() {
        LightworkOptions.CLOUDS.reset();
        LightworkOptions.CLOUD_REACH.reset();
        LightworkOptions.HALO.reset();
        LightworkOptions.HALO_STRENGTH.reset();
        LightworkOptions.SUNBEAMS.reset();
        LightworkOptions.UNDERWATER_SUNBEAMS.reset();
        LightworkOptions.PARTICLE_DENSITY.reset();
        UNLOCKED[0] = false;
    }

    @Test
    void aRowUnderASwitchThatIsOffIsOffThePageAndSearchNamesTheSwitch() {
        LightworkOptions.HALO_STRENGTH.set(1.5F);
        LightworkOptions.HALO.set(false);
        assertFalse(onPage(LightworkOptions.HALO_STRENGTH), "Bloom strength goes with Bloom off");
        assertTrue(onPage(LightworkOptions.HALO), "the switch itself stays");
        Component reason = RowValue.of(LightworkOptions.HALO_STRENGTH).lockedTag();
        assertEquals("lightwork.tag.needs", key(reason));
        assertEquals(LightworkOptions.HALO.labelKey(), key((Component) ((TranslatableContents) reason.getContents()).getArgs()[0]));
        assertEquals(1.5F, (float) LightworkOptions.HALO_STRENGTH.get(), "its value is kept");
        LightworkOptions.HALO.set(true);
        assertTrue(onPage(LightworkOptions.HALO_STRENGTH), "back at once");
        assertEquals(1.5F, (float) LightworkOptions.HALO_STRENGTH.get());
    }

    @Test
    void theStrengthOfSunbeamsStaysWhileAnyOfThemAreOn() {
        LightworkOptions.SUNBEAMS.set(false);
        assertTrue(onPage(LightworkOptions.SUNBEAM_STRENGTH), "the underwater ones go by it as well");
        LightworkOptions.UNDERWATER_SUNBEAMS.set(false);
        assertFalse(onPage(LightworkOptions.SUNBEAM_STRENGTH));
        assertEquals("lightwork.tag.depends", key(RowValue.of(LightworkOptions.SUNBEAM_STRENGTH).lockedTag()));
        LightworkOptions.SUNBEAMS.set(true);
        assertTrue(onPage(LightworkOptions.SUNBEAM_STRENGTH));
    }

    @Test
    void aRowWhoseConditionFailsSaysWhatItDependsOn() {
        LightworkOptions.PARTICLE_DENSITY.set(LightworkOptions.ParticleDensity.OFF);
        assertFalse(onPage(LightworkOptions.DUST_ABOVE_GROUND), "the dust rows go with particles off");
        Component reason = RowValue.of(LightworkOptions.DUST_ABOVE_GROUND).lockedTag();
        assertEquals("lightwork.tag.depends", key(reason));
        assertTrue(reason.toString().contains(LightworkOptions.PARTICLE_DENSITY.labelKey()), "it names the Particles row: " + reason);
        LightworkOptions.PARTICLE_DENSITY.reset();
        assertTrue(onPage(LightworkOptions.DUST_ABOVE_GROUND));
    }

    /**
     * No row can be hidden for good: what hides a row is other rows, never itself, so following
     * them up always ends at rows nothing hides, and every page keeps at least one of those.
     */
    @Test
    void everyHiddenRowCanBeBroughtBack() {
        ModuleRows.declareFarTerrain();
        Map<Option<?>, Set<Option<?>>> graph = new HashMap<>();
        for (Option<?> option : LightworkConfig.registry().all()) {
            graph.put(option, option.dependencies());
        }
        Set<Option<?>> done = new HashSet<>();
        for (Option<?> option : graph.keySet()) {
            assertAcyclic(graph, option, new ArrayList<>(), done);
        }
        Map<String, Boolean> pageHasRoot = new HashMap<>();
        for (Option<?> option : LightworkConfig.registry().all()) {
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
        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.FANCY);
        assertTrue(onPage(LightworkOptions.CLOUD_LAYERS), "Flat and Fancy keep Cloud layers");
        for (Option<?> layeredOnly : List.of(LightworkOptions.CLOUD_REACH, LightworkOptions.CLOUD_SHADOWS, LightworkOptions.CLOUD_LEVELS, LightworkOptions.CLOUD_DENSITY,
                LightworkOptions.CLOUD_LARGEST, LightworkOptions.CLOUD_SIZE_VARIATION, LightworkOptions.CLOUD_TALL,
                LightworkOptions.CLOUD_CLEAR_PATCHES, LightworkOptions.CLOUD_DETAIL, LightworkOptions.CLOUD_CLIMATE,
                LightworkOptions.CLOUD_CLEAR_NIGHTS)) {
            assertFalse(onPage(layeredOnly), layeredOnly.id() + " is off the page under Fancy");
        }
        assertTrue(onPage(LightworkOptions.CLOUD_HEIGHT));
        assertTrue(onPage(LightworkOptions.CLOUD_OPACITY), "every kind of cloud has an opacity");
        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.LAYERED);
        for (Option<?> shown : List.of(LightworkOptions.CLOUD_REACH, LightworkOptions.CLOUD_SHADOWS, LightworkOptions.CLOUD_LEVELS,
                LightworkOptions.CLOUD_HEIGHT, LightworkOptions.CLOUD_DENSITY,
                LightworkOptions.CLOUD_LARGEST, LightworkOptions.CLOUD_SIZE_VARIATION, LightworkOptions.CLOUD_TALL,
                LightworkOptions.CLOUD_CLEAR_PATCHES, LightworkOptions.CLOUD_DETAIL, LightworkOptions.CLOUD_CLIMATE,
                LightworkOptions.CLOUD_CLEAR_NIGHTS)) {
            assertTrue(onPage(shown), shown.id() + " shows with the Layered clouds");
        }
        assertFalse(onPage(LightworkOptions.CLOUD_LAYERS), "Layered clouds have levels, not Fancy's layers");
        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.OFF);
        assertFalse(onPage(LightworkOptions.CLOUD_HEIGHT), "Cloud height goes with the clouds off");
        assertFalse(onPage(LightworkOptions.CLOUD_OPACITY), "and so does Cloud opacity");
        assertTrue(onPage(LightworkOptions.CLOUDS), "the Clouds choice itself always stays");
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
        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.LAYERED);
        LightworkOptions.CLOUD_REACH.set(4096);
        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.FANCY);
        assertFalse(PageModel.onPage(RowValue.of(LightworkOptions.CLOUD_REACH)));
        assertEquals(4096, LightworkOptions.CLOUD_REACH.value(), "hidden, its value is kept");
        assertTrue(LightworkOptions.CLOUD_REACH.isChanged(), "and it still counts as changed (the title's count adds these up)");
        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.LAYERED);
        assertTrue(PageModel.onPage(RowValue.of(LightworkOptions.CLOUD_REACH)));
        assertEquals(4096, LightworkOptions.CLOUD_REACH.value(), "and is the same when it shows again");

        LightworkOptions.CLOUDS.set(LightworkOptions.Clouds.FANCY);
        LightworkConfig.registry().resetAll();
        assertEquals(LightworkOptions.CLOUD_REACH.defaultValue(), LightworkOptions.CLOUD_REACH.get(), "Reset all resets a hidden row too");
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
