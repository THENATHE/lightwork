package com.thenathe.lightwork.api;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;

/**
 * The namespaces Lightwork's assets and ids had up to 2.2.3, when it still went by the names of the mods it was made from.
 * Resource packs, and data in other mods, that were written for those go on working.
 */
public final class FormerNames {
    public static final Set<String> NAMESPACES = Set.of("litelights", "litelights_unified", "litelights_farterrain", "vibrancy", "headroom");
    /** What begins with another word than today's in the shaders: functions, defines and uniforms, the longest first. */
    private static final List<Map.Entry<Pattern, String>> IN_SHADERS = List.of(
        Map.entry(Pattern.compile("\\bLITE_TERRAIN_LITELIGHTS\\b"), "LIGHTWORK_TERRAIN_SHADING"),
        Map.entry(Pattern.compile("\\bLITE_FEATURE_LITE_(?=(?:FOG|SKY|CLOUDS)\\b)"), "LIGHTWORK_FEATURE_OWN_"),
        Map.entry(Pattern.compile("\\bliteAirCover\\b"), "airCover"),
        Map.entry(Pattern.compile("\\bliteAir\\b"), "airInFront"),
        Map.entry(Pattern.compile("\\bLITE(?:LIGHTS)?_(?=[A-Z0-9])"), "LIGHTWORK_"),
        Map.entry(Pattern.compile("\\blite(?:lights)?_(?=\\w)"), "lightwork_"),
        Map.entry(Pattern.compile("\\bLite(?:Lights)?(?=[A-Z])"), "Lightwork"),
        Map.entry(Pattern.compile("VIBRANCY"), "LIGHTING"),
        Map.entry(Pattern.compile("Vibrancy"), "Lighting"),
        Map.entry(Pattern.compile("vibrancy"), "lighting"),
        Map.entry(Pattern.compile("HEADROOM"), "ENGINE"),
        Map.entry(Pattern.compile("Headroom"), "Engine"),
        Map.entry(Pattern.compile("headroom"), "engine"));
    /** One of them at the start of an id, as in {@code "parent": "vibrancy:lamp"} or {@code #include <litelights:fog.glsl>}. */
    private static final Pattern ID = Pattern.compile("(?<![\\w.:/-])(?:litelights|litelights_unified|litelights_farterrain|vibrancy|headroom):(?=[a-z0-9_])");

    private FormerNames() {
    }

    /** The id something has now. Ids of others are returned as they are. */
    public static Identifier current(Identifier id) {
        return NAMESPACES.contains(id.getNamespace()) ? LightworkMod.id(id.getPath()) : id;
    }

    /** A file with the ids in it changed to those of now. */
    public static String inText(String text) {
        return ID.matcher(text).replaceAll(LightworkMod.NAMESPACE + ":");
    }

    /** A shader with the ids in it, and the names it shares with Lightwork's other shaders, changed to those of now. */
    public static String inShader(String text) {
        String renamed = inText(text);
        for (Map.Entry<Pattern, String> name : IN_SHADERS) {
            renamed = name.getKey().matcher(renamed).replaceAll(name.getValue());
        }
        return renamed;
    }

    /** The key a text has now in the language files. */
    public static String textKey(String key) {
        return key
            .replaceFirst("^(key\\.(?:category\\.)?)(?:litelights|vibrancy|headroom)\\.", "$1lightwork.")
            .replaceFirst("^(?:config\\.)?vibrancy\\.", "lightwork.lighting.")
            .replaceFirst("^headroom\\.", "lightwork.engine.")
            .replaceAll("(?<![a-z0-9_])litelights(?![a-z0-9])", "lightwork")
            .replaceAll("(?<=[._])headroom(?=[._]|$)", "engine")
            .replaceAll("(?<=[._])vibrancy(?=[._]|$)", "lighting")
            .replaceAll("(?<=\\.(?:mode|traced_sun|type|quality)\\.)lite(?=\\.|$)", "grid");
    }
}
