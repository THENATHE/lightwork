package com.thenathe.litelights.render.gridrays;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shaders get the grid rays through other files, often without using them, and none of them compiles below GLSL 4.60. The one
 * for far beacon beams was left at 3.30, and as it is only compiled once there is a beacon, far terrain went away with it.
 */
class GridRayShadersTest {
    private static final Pattern VERSION = Pattern.compile("^#version (\\d+)", Pattern.MULTILINE);
    private static final Pattern INCLUDE = Pattern.compile("^\\s*#include <(\\w+):([\\w./]+)>", Pattern.MULTILINE);
    private static final List<Path> ASSETS = Stream.of("core", "farterrain", "vibrancy").map(module -> Path.of("..", module, "src/main/resources/assets")).toList();

    @Test
    void everyShaderWithGridRaysHasTheVersionTheyNeed() throws IOException {
        List<String> tooOld = new ArrayList<>();
        int found = 0;

        for (Path shader : shaders()) {
            String source = Files.readString(shader);

            if (!reachesGridRays(source, new HashSet<>())) {
                continue;
            }

            found++;
            Matcher version = VERSION.matcher(source);

            if (!version.find() || Integer.parseInt(version.group(1)) < 460) {
                tooOld.add(shader.toString());
            }
        }

        assertTrue(found > 10, "only " + found + " shaders with grid rays found");
        assertEquals(List.of(), tooOld);
    }

    private static List<Path> shaders() throws IOException {
        List<Path> shaders = new ArrayList<>();

        for (Path assets : ASSETS) {
            try (Stream<Path> files = Files.walk(assets)) {
                files.filter(file -> file.toString().matches(".*\\.[vfc]sh")).forEach(shaders::add);
            }
        }

        return shaders;
    }

    private static boolean reachesGridRays(String source, Set<String> seen) {
        Matcher include = INCLUDE.matcher(source);

        while (include.find()) {
            String name = include.group(1) + ":" + include.group(2);

            if (name.equals("litelights:grid_rays.glsl") || seen.add(name) && reachesGridRays(read(include.group(1), include.group(2)), seen)) {
                return true;
            }
        }

        return false;
    }

    /** Nothing for the game's own files. */
    private static String read(String namespace, String path) {
        for (Path assets : ASSETS) {
            Path file = assets.resolve(namespace).resolve("shaders/include").resolve(path);

            if (Files.exists(file)) {
                try {
                    return Files.readString(file);
                } catch (IOException problem) {
                    throw new UncheckedIOException(problem);
                }
            }
        }

        return "";
    }
}
