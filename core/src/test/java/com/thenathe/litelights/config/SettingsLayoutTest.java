package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.thenathe.litelights.config.SettingsLayout.Page;
import com.thenathe.litelights.config.SettingsLayout.Row;
import com.thenathe.litelights.config.SettingsLayout.Section;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Where every setting is: each on its field's page once, some on a second one, and every old id somewhere. */
class SettingsLayoutTest {
    private static final Map<String, String> PAGE_NAMES = new LinkedHashMap<>();

    static {
        for (String name : List.of("General", "Colour Grading", "Sky", "Fog", "Water", "Far Terrain", "Vegetation", "Particles", "Weather",
                "Visual Snow", "Outlines", "Dimensions", "Surfaces", "Optimizations")) {
            PAGE_NAMES.put(name, name.toLowerCase().replace(' ', '_'));
        }
        PAGE_NAMES.put("Lighting and Shadows", Pages.SHADOWS);
        PAGE_NAMES.put("Glow and Sunbeams", Pages.LIGHTING);
        PAGE_NAMES.put("Opt.", Pages.OPTIMIZATIONS);
    }

    @TempDir
    static Path configFolder;

    private OptionRegistry registry;

    @BeforeEach
    void loadOptions() {
        UnifiedConfig.loadOptions(configFolder);
        registry = LiteLightsConfig.registry();
    }

    @AfterEach
    void putBack() {
        UnifiedConfig.putBack();
    }

    private Map<Option<?>, List<String>> homes() {
        Map<Option<?>, List<String>> homes = new LinkedHashMap<>();
        for (Page page : SettingsLayout.PAGES) {
            for (Section section : SettingsLayout.sections(page.id(), registry)) {
                for (Row row : section.rows()) {
                    if (!row.mirror()) {
                        homes.computeIfAbsent(row.option(), option -> new ArrayList<>()).add(page.id());
                    }
                }
            }
        }
        return homes;
    }

    @Test
    void everySettingHasOneHome() {
        Map<Option<?>, List<String>> homes = homes();
        for (Option<?> option : registry.all()) {
            assertEquals(List.of(SettingsLayout.homeOf(option)), homes.get(option), option.id());
        }
        assertEquals(registry.all().size(), homes.size());
    }

    @Test
    void noSettingIsLeftOffThePages() {
        List<Option<?>> placed = SettingsLayout.PAGES.stream().flatMap(page -> SettingsLayout.placedOn(page.id(), registry).stream()).toList();
        assertEquals(List.of(), registry.all().stream().filter(option -> !placed.contains(option)).map(Option::id).toList());
    }

    /** A section that no row was planned for would come after the others, open, and with a caption nobody chose. */
    @Test
    void everySectionHasACaptionAndIsWhereItWasPlanned() {
        JsonObject captions = UnifiedConfig.english();
        for (Page page : SettingsLayout.PAGES) {
            for (Section section : SettingsLayout.sections(page.id(), registry)) {
                String parent = Pages.captionKey(Pages.parentSection(section.id()));
                assertTrue(captions.has(Pages.captionKey(section.id())) && captions.has(parent), section.id() + " on " + page.id());
            }
        }
        assertEquals(List.of("light_and_shadows", "ray_traced", "shadows", "sunlight", "light", "fine_tuning", "casting_lights", "mobs", "mobs_more",
                "bounced_light"), sectionIds(Pages.SHADOWS));
        assertEquals(List.of("bloom", "glow_and_heat", "light_rays", "light_rays_more"), sectionIds(Pages.LIGHTING));
        assertEquals(List.of("shine", "shine_more", "relief", "relief_more", "glint", "glint_more"), sectionIds(Pages.SURFACES));
        assertEquals(List.of("everything", "image", "hdr", "compatibility"), sectionIds(Pages.GENERAL));
        assertEquals(List.of("grading", "grade", "colour_channels"), sectionIds(Pages.COLOUR_GRADING));
        assertEquals(List.of("sky", "clouds", "cloud_shape"), sectionIds(Pages.SKY));
        assertEquals(List.of("fog", "mist"), sectionIds(Pages.FOG));
        assertEquals(List.of("visual_snow", "visual_snow/on_blocks", "visual_snow/sheltered", "visual_snow/plants", "snowy_leaves",
                "far_snow"), sectionIds(Pages.VISUAL_SNOW));
        assertEquals(List.of("colour", "reflections", "foam", "ocean_waves", "surface", "splashes", "large_textures"),
                sectionIds(Pages.WATER));
        assertEquals(List.of("outlines", "outlines_more"), sectionIds(Pages.OUTLINES));
        assertEquals(List.of("worn", "held", "blocks", "trees", "ground"), sectionIds(Pages.SHAPES));
    }

    private List<String> sectionIds(String page) {
        return SettingsLayout.sections(page, registry).stream().map(Section::id).toList();
    }

    @Test
    void theOptimizationsPageHasEveryRowOfItsList() {
        List<Section> groups = SettingsLayout.sections(Pages.OPTIMIZATIONS, registry);
        assertEquals(List.of("shadows_and_light", "rendering", "terrain_and_chunks", "entities", "small_work", "memory_and_loading",
                "world_and_server", "network", "measuring"), groups.stream().map(Section::id).toList());
        List<Row> rows = groups.stream().flatMap(group -> group.rows().stream()).toList();
        assertEquals(80, rows.size());
        assertEquals(19, rows.stream().filter(Row::mirror).count());
        assertTrue(groups.stream().allMatch(Section::startsFolded), "every group is closed until it is opened or has a changed row");
    }

    @Test
    void everyOldSettingIsAnOptionOnThePagesOfThePlan() {
        Set<String> seen = new HashSet<>();
        for (String line : UnifiedConfig.resource("old-setting-ids.tsv").split("\n")) {
            String[] cells = line.split("\t");
            assertTrue(seen.add(cells[0] + cells[1]), line);
            Option<?> option = registry.get(cells[2]);
            if (cells[3].equals("removed")) {
                assertNull(option, line);
                continue;
            }
            assertTrue(option != null, line);
            assertEquals(Arrays.stream(cells[3].split(" \\+ |, ")).map(PAGE_NAMES::get).sorted().toList(),
                    SettingsLayout.pagesOf(option).stream().sorted().toList(), line);
        }
        assertEquals(285, seen.stream().filter(id -> id.startsWith("litelights")).count());
        assertEquals(38, seen.stream().filter(id -> id.startsWith("vibrancy")).count());
        for (String id : UnifiedConfig.json(UnifiedConfig.resource("litelights-1.3.8.json")).getAsJsonObject("options").keySet()) {
            assertTrue(seen.contains("litelights" + id), id + " of a real file is in the plan");
        }
    }

    @Test
    void everyVibrancySettingOfThePlanIsKnownToTheImport() {
        for (String line : UnifiedConfig.resource("old-setting-ids.tsv").split("\n")) {
            String[] cells = line.split("\t");
            if (cells[0].equals("vibrancy")) {
                OldVibrancySetting.of(cells[1]);
                assertEquals(SettingsMerge.COPIED.getOrDefault(cells[1], cells[2]), cells[2]);
            }
        }
    }

    @Test
    void aSettingOnTwoPagesCountsOnce() {
        LightOptions.MOST_LIGHTS.set(100);
        assertEquals(List.of(Pages.SHADOWS, Pages.OPTIMIZATIONS), SettingsLayout.pagesOf(LightOptions.MOST_LIGHTS));
        assertEquals(1, registry.changedCount());
        SettingsLayout.resetOptimizations(registry);
        assertEquals(0, registry.changedCount());
    }

    @Test
    void turningOptimizationsOffLeavesNumbersAlone() {
        LightOptions.MOST_LIGHTS.set(100);
        LiteLightsOptions.UPSCALING.set(LiteLightsOptions.Upscaling.FSR1);
        SettingsLayout.turnOffOptimizations(registry);
        assertEquals(100, LightOptions.MOST_LIGHTS.get());
        assertFalse(LightOptions.GRID_FIRST.get());
        assertFalse(LiteLightsOptions.GATHERED_SUNBEAMS.get());
        assertEquals(LiteLightsOptions.Upscaling.OFF, LiteLightsOptions.UPSCALING.get());
        assertEquals(OptimizationOptions.LeafCulling.SOLID, OptimizationOptions.LEAF_CULLING.get(), "not built yet, so left alone");
    }

    @Test
    void everyMirrorShowsARowOfAnotherPage() {
        for (Page page : SettingsLayout.PAGES) {
            for (Section section : SettingsLayout.sections(page.id(), registry)) {
                assertFalse(section.rows().isEmpty(), page.id() + "/" + section.id());
                for (Row row : section.rows()) {
                    String home = SettingsLayout.homeOf(row.option());
                    assertEquals(!home.equals(page.id()), row.mirror(), row.option().id() + " on " + page.id());
                    assertTrue(SettingsLayout.pagesOf(row.option()).contains(page.id()), row.option().id());
                    assertTrue(SettingsLayout.sections(home, registry).stream().flatMap(at -> at.rows().stream())
                            .anyMatch(at -> at.option() == row.option() && !at.mirror()), row.option().id() + " is at home on " + home);
                }
            }
        }
    }

    @Test
    void theNavigationHasThePagesInOrder() {
        assertEquals(SettingsLayout.PAGES.stream().map(Page::id).toList(), Pages.all().stream().map(Pages.PageInfo::id)
                .filter(id -> SettingsLayout.PAGES.stream().anyMatch(page -> page.id().equals(id))).toList());
        // About lists mods, and the rows on Overlays are added by their module when the game starts
        Set<String> withoutRows = Set.of(Pages.ABOUT, Pages.OVERLAYS);
        for (Page page : SettingsLayout.PAGES) {
            assertEquals(withoutRows.contains(page.id()), SettingsLayout.placedOn(page.id(), registry).isEmpty(), page.id() + " has rows");
        }
    }
}
