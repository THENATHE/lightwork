package com.thenathe.lightwork.lighting.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The lamps light the terrain where it has the very same depth, so the two vertex shaders have to come to the same place in the
 * same steps, and to say that no driver may go about it in another way.
 */
class SameDepthTest {
    private static final Path TERRAIN = Path.of("../core/src/main/resources/assets/lightwork/shaders/sodium/block_layer_opaque.vsh");
    private static final Path LIGHTING = Path.of("src/main/resources/assets/lightwork/shaders");
    private static final Pattern PLACE_ON_SCREEN = Pattern.compile("gl_Position = (u_[^;]+);");

    @Test
    void bothPlacesAreInvariant() throws IOException {
        for (Path shader : new Path[] {TERRAIN, LIGHTING.resolve("lamps_together/render.vsh")}) {
            assertTrue(Files.readString(shader).contains("\ninvariant gl_Position;\n"), shader.toString());
        }
    }

    @Test
    void bothAreWorkedOutInTheSameSteps() throws IOException {
        String terrain = Files.readString(TERRAIN);
        String place = Files.readString(LIGHTING.resolve("include/terrain_position.glsl"));

        assertEquals(placeOnScreen(terrain), placeOnScreen(Files.readString(LIGHTING.resolve("lamps_together/render.vsh"))));
        assertTrue(terrain.contains("vec3 regionToSection = u_RegionOffset + lightwork_section_offset(_draw_id);"));
        assertTrue(terrain.contains("vec3 position = _vert_position + regionToSection;"));
        assertTrue(place.contains("vec3 position = (_vert_position + (regionOrigin + sectionOffset())) - u_CameraOffset;"));

        for (String moved : new String[] {"position += lightwork_vegetation_offset(unmoved, _vert_tex_diffuse_coord, _vert_tex_diffuse_coord_bias);",
                "position += lightwork_hanging_offset(unmoved);"}) {
            assertTrue(terrain.contains(moved) && place.contains(moved), moved);
        }
    }

    private static String placeOnScreen(String shader) {
        Matcher found = PLACE_ON_SCREEN.matcher(shader);
        assertTrue(found.find());
        return found.group(1);
    }
}
