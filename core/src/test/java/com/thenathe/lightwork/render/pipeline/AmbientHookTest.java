package com.thenathe.lightwork.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The hook for the lighting module's light volume in Sodium's terrain shader: what its two stages and the lighting module's Java have to agree on. */
class AmbientHookTest {
    private static final Path SHADERS = Path.of("src/main/resources/assets/lightwork/shaders");
    private static final Path LIGHTING = Path.of("../lighting/src/main");
    private static final Pattern VARYING = Pattern.compile("layout\\(location = (\\d+)\\) (?:flat )?(?:in|out) (?:flat )?(?:in |out )?(\\w+ \\w+);");

    @Test
    void bothStagesHaveTheSameVaryingsAtPlacesOfTheirOwn() throws IOException {
        String includes = "assets/lightwork/shaders/include/";
        Map<Integer, String> vertex = varyings(List.of(SHADERS.resolve("sodium/block_layer_opaque.vsh"), SHADERS.resolve("include/hooks/ambient_vertex.glsl")));
        Map<Integer, String> fragment = varyings(List.of(SHADERS.resolve("sodium/block_layer_opaque.fsh"), SHADERS.resolve("include/hooks/ambient.glsl"),
            LIGHTING.resolve("resources").resolve(includes + "traced_light.glsl")));
        assertEquals(vertex, fragment);
        assertEquals("int v_TracedSection", vertex.get(8));
    }

    @Test
    void lightingAndTheHookUseTheSameDefine() throws IOException {
        String terrain = Files.readString(LIGHTING.resolve("java/com/thenathe/lightwork/lighting/ambient/AmbientTerrain.java"));
        assertTrue(terrain.contains("\"" + AmbientVariants.DEFINE + "\""));
        for (String hook : List.of("ambient.glsl", "ambient_vertex.glsl")) {
            assertTrue(Files.readString(SHADERS.resolve("include/hooks").resolve(hook)).contains("defined(" + AmbientVariants.DEFINE + ")"), hook);
        }
        assertTrue(terrain.contains("\"" + AmbientVariants.RELIEF_DEFINE + "\""));
        assertTrue(Files.readString(SHADERS.resolve("include/hooks/relief.glsl")).contains("defined(" + AmbientVariants.RELIEF_DEFINE + ")"));
    }

    /** Core has to know both, or a driver that rejects one would cost the terrain Lightwork's shader altogether. */
    @Test
    void lightingAndTheTerrainUseTheSameDefinesForCutoutDepth() throws IOException {
        String cutout = Files.readString(LIGHTING.resolve("java/com/thenathe/lightwork/lighting/ambient/CutoutDepth.java"));
        String terrain = Files.readString(SHADERS.resolve("sodium/block_layer_opaque.fsh"));
        for (String define : List.of(AmbientVariants.CUTOUT_FIRST_DEFINE, AmbientVariants.CUTOUT_KNOWN_DEFINE)) {
            assertTrue(cutout.contains("\"" + define + "\""), define);
            assertTrue(terrain.contains("#ifdef " + define + "\n"), define);
        }
    }

    private static Map<Integer, String> varyings(List<Path> files) throws IOException {
        Map<Integer, String> found = new TreeMap<>();
        for (Path file : files) {
            Matcher matcher = VARYING.matcher(Files.readString(file));
            while (matcher.find()) {
                // the fragment stage's output, not a varying
                if (matcher.group(2).equals("vec4 fragColor")) {
                    continue;
                }
                String before = found.put(Integer.parseInt(matcher.group(1)), matcher.group(2));
                assertTrue(before == null, file + ": location " + matcher.group(1) + " is taken by " + before);
            }
        }
        return found;
    }
}
