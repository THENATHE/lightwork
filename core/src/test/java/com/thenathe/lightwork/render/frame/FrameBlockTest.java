package com.thenathe.lightwork.render.frame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FrameBlockTest {
    private static final Pattern MEMBER = Pattern.compile("(?m)^    (mat4|vec4|ivec4|uvec4) (\\w+)(?:\\[(\\d+)])?;");
    private static final Pattern CONSTANT = Pattern.compile("(?m)^const int LIGHTWORK_(\\w+) = (\\d+);");

    @Test
    @DisplayName("the buffer is as large as the shaders' LightworkFrame, which ends with the block grid and how far aside the level is drawn")
    void sizeMatchesTheShaders() throws IOException {
        String source = frameSource();
        String block = source.substring(source.indexOf("uniform LightworkFrame {"), source.indexOf("\n};"));
        Matcher member = MEMBER.matcher(block);
        List<String> names = new ArrayList<>();
        int size = 0;
        while (member.find()) {
            names.add(member.group(2));
            int count = member.group(3) == null ? 1 : Integer.parseInt(member.group(3));
            size += count * (member.group(1).equals("mat4") ? 64 : 16);
        }
        assertEquals(block.lines().filter(line -> line.matches("    \\w.*;.*")).count(), names.size(), "a member of a type this test doesn't know");
        assertTrue(names.size() > 40, names::toString);
        assertEquals(List.of("LightworkGridLow", "LightworkGridHigh", "LightworkGridTable", "LightworkGridFootprint", "LightworkJitter"), names.subList(names.size() - 5, names.size()));
        assertEquals(FrameUniforms.SIZE, size);
    }

    @Test
    @DisplayName("bits that the shaders name like FrameFlags does have the same value there, and the pixel lock bits don't overlap")
    void bitsMatchTheShaders() throws IOException, ReflectiveOperationException {
        Matcher constant = CONSTANT.matcher(frameSource());
        Map<String, Integer> shared = new TreeMap<>();
        while (constant.find()) {
            Field field;
            try {
                field = FrameFlags.class.getField(constant.group(1));
            } catch (NoSuchFieldException onlyInShaders) {
                continue;
            }
            int value = Integer.parseInt(constant.group(2));
            assertEquals(field.getInt(null), value, constant.group(1));
            shared.put(constant.group(1), value);
        }
        List<String> pixelLockBits = List.of("LOCK_SHADOWS", "LOCK_LIGHT_RAYS", "LIGHT_ABOVE_WHITE", "REUSED_SHADOWS", "REUSED_MOB_SHADOWS", "TEST_NO_RAYS", "TEST_CUBES");
        assertTrue(shared.keySet().containsAll(pixelLockBits), shared::toString);
        assertEquals(pixelLockBits.size(), Integer.bitCount(pixelLockBits.stream().mapToInt(shared::get).reduce(0, (a, b) -> a | b)));
    }

    private static String frameSource() throws IOException {
        try (var file = FrameBlockTest.class.getResourceAsStream("/assets/lightwork/shaders/include/frame.glsl")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
