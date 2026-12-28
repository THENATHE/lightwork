package com.thenathe.litelights.config;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The settings pages, in the order the navigation shows them, and what modules add to them.
 *
 * <p>A page lists its options by section, as {@link SettingsLayout} arranges them. Sections can
 * start folded. A section id with a slash, such as {@code storm_fog/rain}, is a sub-section: its
 * options show in the {@code storm_fog} section under a "Rain" sub-heading
 * ({@code litelights.section.storm_fog.rain}), and Sodium's screen gives it a group of its own.
 * Modules can add pages of their own and add rows (notes, buttons, sub-screens,
 * rows bound to their own data) to any page through a {@link PageContributor}.
 */
public final class Pages {
    public static final String GENERAL = "general";
    public static final String SKY = "sky";
    public static final String FOG = "fog";
    public static final String LIGHTING = "lighting";
    public static final String COLOUR_GRADING = "colour_grading";
    /** Everything about light and shadows since both mods' settings are one list; it keeps the Shadows page's id. */
    public static final String SHADOWS = "shadows";
    /** Shine, relief and glint. */
    public static final String SURFACES = "surfaces";
    /** Every setting that saves work, many of them also on the page of their field. */
    public static final String OPTIMIZATIONS = "optimizations";
    public static final String WATER = "water";
    public static final String VEGETATION = "vegetation";
    public static final String PARTICLES = "particles";
    public static final String WEATHER = "weather";
    public static final String VISUAL_SNOW = "visual_snow";
    public static final String OUTLINES = "outlines";
    /** What is flat in the game and gets a thickness. */
    public static final String SHAPES = "shapes";
    public static final String DIMENSIONS = "dimensions";
    public static final String OVERLAYS = "overlays";
    public static final String ABOUT = "about";

    /**
     * A page in the navigation. {@code order} sorts pages; the built-in ones use 100, 200 and so
     * on, so a module page can go between them. {@code icon} names one of the screen's icons
     * (a page id such as "water", or "module" for a generic one).
     */
    public record PageInfo(String id, String labelKey, String icon, int order) {
    }

    private static final List<PageInfo> PAGES = new CopyOnWriteArrayList<>();
    private static final Map<String, List<PageContributor>> CONTRIBUTORS = new ConcurrentHashMap<>();
    private static final Map<String, String> SECTION_NAMES = new ConcurrentHashMap<>();
    private static final Map<String, List<String>> LEADING_SECTIONS = new ConcurrentHashMap<>();

    static {
        int order = 0;
        for (SettingsLayout.Page page : SettingsLayout.PAGES) {
            order += 100;
            PAGES.add(new PageInfo(page.id(), page.labelKey(), page.id(), order));
        }
    }

    private Pages() {
    }

    /** Adds a page. Its label is the translation of {@code labelKey}. */
    public static void register(PageInfo page) {
        if (find(page.id()) != null) {
            throw new IllegalArgumentException("Page " + page.id() + " already exists");
        }
        PAGES.add(page);
    }

    public static List<PageInfo> all() {
        List<PageInfo> sorted = new ArrayList<>(PAGES);
        sorted.sort(Comparator.comparingInt(PageInfo::order));
        return sorted;
    }

    public static PageInfo find(String id) {
        return PAGES.stream().filter(page -> page.id().equals(id)).findFirst().orElse(null);
    }

    /**
     * Adds rows to a page. The contributor runs every time the screen builds the page, so rows
     * can come from live data (one row per block, the current build status).
     */
    public static void contribute(String page, PageContributor contributor) {
        CONTRIBUTORS.computeIfAbsent(page, key -> new CopyOnWriteArrayList<>()).add(contributor);
    }

    public static List<PageContributor> contributors(String page) {
        return CONTRIBUTORS.getOrDefault(page, List.of());
    }

    /**
     * Gives a section a caption that isn't a translation key, for sections made from data (one
     * per modded dimension). Other sections use {@code litelights.section.<section>}.
     */
    public static void nameSection(String page, String section, String caption) {
        SECTION_NAMES.put(page + "/" + section, caption);
    }

    /** The literal caption given with {@link #nameSection}, or null. */
    public static String sectionName(String page, String section) {
        return SECTION_NAMES.get(page + "/" + section);
    }

    /**
     * Puts a section above the page's option sections, for rows a contributor adds (General's
     * Getting started). Sections placed first keep the order they were placed in.
     */
    public static void placeSectionFirst(String page, String section) {
        List<String> leading = LEADING_SECTIONS.computeIfAbsent(page, key -> new CopyOnWriteArrayList<>());
        if (!leading.contains(section)) {
            leading.add(section);
        }
    }

    /** The section a section id shows in: {@code storm_fog} for {@code storm_fog/rain}, the id itself otherwise. */
    public static String parentSection(String section) {
        int slash = section.indexOf('/');
        return slash < 0 ? section : section.substring(0, slash);
    }

    /** Whether the section id is a sub-section, shown under a sub-heading inside its parent. */
    public static boolean isSubsection(String section) {
        return section.indexOf('/') >= 0;
    }

    /** The caption's translation key: {@code litelights.section.storm_fog.rain} for {@code storm_fog/rain}. */
    public static String captionKey(String section) {
        return "litelights.section." + section.replace('/', '.');
    }

    public static List<String> leadingSections(String page) {
        return LEADING_SECTIONS.getOrDefault(page, List.of());
    }
}
