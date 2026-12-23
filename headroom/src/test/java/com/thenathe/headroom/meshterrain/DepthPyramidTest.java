package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.headroom.meshterrain.DepthPyramid.Level;
import com.thenathe.headroom.vulkan.ShaderCompiler;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.util.shaderc.Shaderc;

class DepthPyramidTest {
    @Test
    @DisplayName("the shader that makes the pyramid compiles")
    void compiles() {
        long result = ShaderCompiler.compile("pyramid.comp", Shaderc.shaderc_compute_shader, DepthPyramid.source(), true);
        assertTrue(Shaderc.shaderc_result_get_length(result) > 0);
        Shaderc.shaderc_result_release(result);
    }

    @Test
    @DisplayName("levels halve down to one value, one behind the other, and cover pictures of every size")
    void halves() {
        assertEquals(List.of(new Level(4, 3, 0), new Level(2, 2, 12), new Level(1, 1, 16)), DepthPyramid.levels(7, 5));
        assertEquals(List.of(new Level(1, 1, 0)), DepthPyramid.levels(1, 1));
        for (int width : new int[] {1, 2, 853, 854, 1920, 2559, 3840}) {
            for (int height : new int[] {1, 479, 480, 1080, 2160}) {
                List<Level> levels = DepthPyramid.levels(width, height);
                int start = 0;
                for (int i = 0; i < levels.size(); i++) {
                    Level level = levels.get(i);
                    assertEquals(start, level.start());
                    // where terrain.task looks for the last pixel
                    assertTrue(width - 1 >> i + 1 < level.width() && height - 1 >> i + 1 < level.height(), () -> level + " of " + width + " x " + height);
                    start = level.end();
                }
                assertEquals(new Level(1, 1, start - 1), levels.getLast());
            }
        }
    }

    @Test
    @DisplayName("the level that is looked at has a box in two values each way, and is there for the largest box")
    void findsLevel() {
        for (int size : new int[] {1, 2, 3, 480, 854, 3840}) {
            for (int first = 0; first < size; first += 1 + size / 50) {
                for (int last = first; last < size; last++) {
                    int across = last - first;
                    // as in terrain.task, where findMSB is the place of the highest bit
                    int level = across <= 2 ? 1 : 32 - Integer.numberOfLeadingZeros(across - 1);
                    assertTrue((last >> level) - (first >> level) <= 1, first + " to " + last);
                    assertTrue(level <= DepthPyramid.levels(size, 1).size(), first + " to " + last);
                }
            }
        }
    }
}
