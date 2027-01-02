package com.thenathe.lightwork.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Shaders follow addresses from the grid's table of sections, and a read outside of the table took a graphics card
 * down (docs/DECISIONS.md, "Lost graphics devices"). So whoever reads it asks {@code lightwork_grid_has} first.
 */
class GridReadersTest {
    private static final Pattern FUNCTION = Pattern.compile("^\\w+ (\\w+)\\([^;{]*\\) \\{$.*?^}$", Pattern.MULTILINE | Pattern.DOTALL);

    @Test
    void everyReadOfTheTableIsInsideOfIt() throws IOException {
        List<String> readers = new ArrayList<>();
        for (Path file : shaders()) {
            Matcher functions = FUNCTION.matcher(Files.readString(file));
            while (functions.find()) {
                String body = functions.group();
                int read = body.indexOf("lightwork_grid_section(");
                if (read < 0 || functions.group(1).equals("lightwork_grid_section")) {
                    continue;
                }
                readers.add(functions.group(1));
                int asked = body.indexOf("lightwork_grid_has(");
                assertTrue(asked >= 0 && asked < read, functions.group(1) + " in " + file + " reads the table for a place that may be outside of it");
            }
        }
        assertTrue(readers.containsAll(List.of("lightwork_grid_trace", "lightwork_block_at")), "found only " + readers);
    }

    private static List<Path> shaders() throws IOException {
        List<Path> all = new ArrayList<>();
        for (Path folder : List.of(Path.of("src/main/resources"), Path.of("../lighting/src/main/resources"))) {
            try (Stream<Path> files = Files.walk(folder)) {
                files.filter(file -> file.toString().matches(".*\\.(glsl|fsh|vsh)")).forEach(all::add);
            }
        }
        return all;
    }
}
