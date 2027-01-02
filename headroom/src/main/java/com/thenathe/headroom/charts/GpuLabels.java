package com.thenathe.headroom.charts;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Where the labels of render passes and of the groups inside them belong. The game and Lightwork label all of theirs. A
 * label that isn't here, such as one of another mod, gets an entry of its own name in "other passes".
 */
final class GpuLabels {
    static final GpuPart LEVEL = GpuPart.at("level");
    static final GpuPart GUI = GpuPart.at("gui");

    private static final GpuPart LIGHTWORK = LEVEL.part("Lightwork");
    private static final GpuPart TERRAIN = LEVEL.part("terrain");
    private static final GpuPart SKY = LEVEL.part("sky");
    private static final String OTHERS = "other passes";
    private static final String OUR_PREFIX = "LiteLights ";
    private static final String GAMES_POST_PASS = "Post pass ";

    /** Passes, and work that was named with GpuSections. */
    private static final Map<String, GpuPart> PASSES = new HashMap<>();
    /** What labels with a changing end begin with. */
    private static final Map<String, GpuPart> PASS_BEGINNINGS = new LinkedHashMap<>();
    /** Groups inside the passes that draw the level. */
    private static final Map<String, GpuPart> GROUPS = new HashMap<>();

    static {
        // the game's passes; what is between the groups of the first few is the level's own
        passes("level", "level", "Main", "Solid", "Main (translucent, LiteLights)", "OIT");
        passes("level/sky", "Sky");
        passes("level/weather and particles/clouds", "Clouds");
        passes("level/terrain/water mask", "Water mask");
        // Sodium draws both within the group that the game has for the first
        passes("level/terrain/solid", "terrain, solid");
        passes("level/terrain/cutout", "terrain, cutout");
        passes("level/terrain/cutout, depth first", "terrain, cutout depth");
        passes("level/mobs and features/through walls", "See through features", "Always on top features", "Integrate always on top depth");
        passes("level/mobs and features/glowing outline", "Outline");
        passes("level/hand", "Item in hand", "Integrate 3d hud depth", "3d crosshair");
        passes("level/hand/screen effects", "Screen effects");
        passes("gui", "gui", "GUI before blur", "GUI after blur", "Cubemap");
        passes("gui/mobs and charts", "Picture in picture");
        passes("gui/menu outlines", "LiteLights menu outlines");
        passes("textures", "Update light");
        begin("Animate ", "textures/animated");
        passes("copy to the screen", "copy to the screen", "Blit render target");

        passes("level/Lightwork/sun shadows/rays", "LiteLights shadow rays");
        passes("level/Lightwork/sun shadows/blur", "LiteLights shadow blur");
        begin("Update sky light ", "level/Lightwork/sun shadows/End flash map");
        passes("level/Lightwork/sun shadows/End flash map", "Clear sky light entity shadow map");
        passes("level/Lightwork/torch light/torch rays", "Lamp shadow rays");
        passes("level/Lightwork/torch light/moving light rays", "Moving lamp shadow rays");
        passes("level/Lightwork/torch light/light on land", "Light on solid terrain", "light of lamps on land");
        passes("level/Lightwork/torch light/light on water and glass", "Light on translucent surfaces", "light of lamps on water and glass");
        passes("level/Lightwork/torch light/light on mobs", "light of lamps on mobs");
        passes("level/Lightwork/torch light/layers of mobs", "Layers of entities");
        passes("level/Lightwork/torch light/preparation", "Subtle light tiles", "Clear missing material", "Clear empty shadow map");
        passes("level/Lightwork/sun shadows/light of its own", "light of the sun by itself");
        passes("level/Lightwork/bounced light/on mobs", "bounced light on mobs");
        passes("level/Lightwork/bounced light/light on surfaces", "Light on surfaces");
        passes("level/Lightwork/bounced light/light from surfaces", "Light from surfaces");
        passes("level/Lightwork/bounced light/bounces", "Bounced light", "Bounced light on entities");
        passes("level/Lightwork/bounced light/result", "Bounced light to draw");
        passes("level/Lightwork/what rays hit/block grid", "block grid");
        passes("level/Lightwork/what rays hit/hardware scene, blocks", "hardware scene, blocks");
        passes("level/Lightwork/what rays hit/hardware scene, mobs", "hardware scene, mobs", "Read a mob's texture");
        passes("level/Lightwork/reflections/shiny blocks", "LiteLights reflection tiles", "LiteLights reflection maps", "Surface shading", "Surface depth");
        passes("level/Lightwork/reflections/copy of the scene", "LiteLights scene copy");
        passes("level/Lightwork/far terrain/land", "LiteLights far terrain");
        passes("level/Lightwork/far terrain/shadows", "LiteLights far shadows");
        passes("level/Lightwork/far terrain/smoothing", "LiteLights far terrain smoothing");
        passes("level/Lightwork/far terrain/snow", "LiteLights far snow");
        passes("level/Lightwork/far terrain/beacon beams", "LiteLights far beacon beams");
        passes("level/Lightwork/clouds and sky/clouds", "LiteLights layered clouds");
        passes("level/Lightwork/clouds and sky/clouds/inside a cloud", "LiteLights inside a layered cloud");
        passes("level/Lightwork/clouds and sky/rain curtains", "LiteLights layered rain curtains");
        passes("level/Lightwork/clouds and sky/cloud shadows", "LiteLights layered cloud shadows", "LiteLights layered cloud shade map");
        passes("level/Lightwork/clouds and sky/fireworks and rainbow", "LiteLights fireworks and rainbow", "LiteLights firework depth");
        passes("level/Lightwork/mist and sunbeams/mist", "LiteLights mist field", "LiteLights mist field composite");
        passes("level/Lightwork/mist and sunbeams/sunbeams/onto the picture", "LiteLights light rays composite", "LiteLights light rays settling",
            "LiteLights light shafts composite");
        begin("LiteLights light rays", "level/Lightwork/mist and sunbeams/sunbeams/through the air");
        // the ray traced ones, which are drawn together with the shafts of lamps
        begin("LiteLights light shafts", "level/Lightwork/mist and sunbeams/sunbeams/through the air");
        passes("level/Lightwork/mist and sunbeams/under water", "LiteLights camera water fog", "LiteLights underwater blur");
        begin("LiteLights bloom", "level/Lightwork/picture/bloom");
        passes("level/Lightwork/picture/bloom/what glows", "LiteLights bloom prefilter", "LiteLights bloom hand cover");
        passes("level/Lightwork/picture/bloom/blur", "LiteLights bloom");
        begin("LiteLights enchantment outline", "level/Lightwork/picture/enchantment outline");
        passes("level/Lightwork/picture/anti-aliasing", "LiteLights TAA", "LiteLights TAA opaque depth", "LiteLights FXAA");
        begin("LiteLights FSR", "level/Lightwork/picture/upscaling");
        passes("level/Lightwork/picture/upscaling/movement", "LiteLights FSR 3 prepare inputs");
        passes("level/Lightwork/picture/upscaling/changes in light", "LiteLights FSR 3 depth and change", "LiteLights FSR 3 shading change",
            "LiteLights FSR 3 shading change 1/4", "LiteLights FSR 3 shading change 1/8");
        passes("level/Lightwork/picture/upscaling/what to keep", "LiteLights FSR 3 reactive mask", "LiteLights FSR 3 prepare reactivity");
        passes("level/Lightwork/picture/upscaling/flicker", "LiteLights FSR 3 luma instability");
        passes("level/Lightwork/picture/upscaling/joining frames", "LiteLights FSR 3 accumulate");
        passes("level/Lightwork/picture/upscaling/sharpening", "LiteLights FSR 3 RCAS");
        passes("level/Lightwork/picture/upscaling", "LiteLights upscale (bilinear)");
        passes("level/Lightwork/picture/heat shimmer", "LiteLights heat shimmer");
        passes("level/Lightwork/picture/tonemap", "LiteLights tonemap");
        passes("level/Lightwork/picture/HDR output", "LiteLights HDR output");
        passes("level/mobs and features/translucent, other mods", "LiteLights translucent without OIT");
        passes("level/mobs and features/models posed on the card", "models posed on the card");

        for (String label : List.of("Blit sky", "Sky disc", "Sky occluder", "Sunrise sunset", "Stars", "End sky")) {
            groups("level/sky/" + label, label);
        }
        groups("level/sky", "Sky");
        groups("level/sky/Lightwork's sky", "LiteLights sky");
        groups("level/weather and particles/clouds", "Clouds", "Blit clouds", "LiteLights clouds");
        groups("level/weather and particles/rain and snow", "Weather");
        groups("level/weather and particles/particles", "Particle");
        groups("level/weather and particles/world border", "World Border");
        groups("level/Lightwork/clouds and sky/clouds", "LiteLights layered clouds");
        groups("level/Lightwork/clouds and sky/sky events", "LiteLights sky events");
        groups("level/terrain", "Terrain");
        groups("level/terrain/solid", "Terrain layer: solid");
        groups("level/terrain/cutout", "Terrain layer: cutout");
        groups("level/terrain/translucent", "Terrain layer: translucent");
        groups("level/mobs and features/mobs and block entities", "Entity Model");
        groups("level/mobs and features/items", "Item");
        groups("level/mobs and features/block models", "Block Model", "Moving Block");
        groups("level/mobs and features/round shadows", "Shadow");
        groups("level/mobs and features/text", "Text");
        groups("level/mobs and features/lines and boxes", "Shape Outline", "Gizmo", "Leash");
        groups("level/mobs and features/custom", "Custom");
        // the steps of the one pass for Improved Transparency, which lead back into the groups above
        groups("level", "Depth Bounds", "Depth Bounds Cull", "Transmittance", "Accumulate");
        groups("level/blending", "Composite");
    }

    private GpuLabels() {
    }

    private static void passes(String path, String... labels) {
        for (String label : labels) {
            PASSES.put(label, GpuPart.at(path));
        }
    }

    private static void groups(String path, String... labels) {
        for (String label : labels) {
            GROUPS.put(label, GpuPart.at(path));
        }
    }

    private static void begin(String beginning, String path) {
        PASS_BEGINNINGS.put(beginning, GpuPart.at(path));
    }

    /** @param open what the work around the pass belongs to */
    static GpuPart ofPass(String label, GpuPart open) {
        GpuPart known = PASSES.get(label);
        if (known != null) {
            return known;
        }
        if (label.startsWith(GAMES_POST_PASS)) {
            return open.isWithin(GUI) ? GUI.part("blur") : GpuPart.at("post effects");
        }
        GpuPart part = findByBeginning(label);
        if (part == null) {
            part = placeOfOthers(label, open);
        }
        PASSES.put(label, part);
        return part;
    }

    private static @Nullable GpuPart findByBeginning(String label) {
        for (Map.Entry<String, GpuPart> beginning : PASS_BEGINNINGS.entrySet()) {
            if (label.startsWith(beginning.getKey())) {
                return beginning.getValue();
            }
        }
        return null;
    }

    private static GpuPart placeOfOthers(String label, GpuPart open) {
        if (label.startsWith(OUR_PREFIX)) {
            return LIGHTWORK.part(OTHERS).part(label.substring(OUR_PREFIX.length()));
        }
        GpuPart around = open.isWithin(LEVEL) ? LEVEL : open.isWithin(GUI) ? GUI : GpuPart.FRAME;
        return around.part(OTHERS).part(label);
    }

    /** The same groups draw the item in the hand and the mobs in menus. There they are a part of what is open. */
    static GpuPart ofGroup(String label, GpuPart open) {
        boolean isTheLevels = open == LEVEL || open.isWithin(TERRAIN) || open.isWithin(SKY);
        GpuPart known = isTheLevels ? GROUPS.get(label) : null;
        return known != null ? known : open.part(label);
    }
}
