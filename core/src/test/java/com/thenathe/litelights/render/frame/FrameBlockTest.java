package com.thenathe.litelights.render.frame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FrameBlockTest {
    private static final Pattern MEMBER = Pattern.compile("(?m)^    (mat4|vec4|ivec4|uvec4) (\\w+)(?:\\[(\\d+)])?;");

    @Test
    @DisplayName("the buffer is as large as the shaders' LiteFrame, which ends with the block grid and how far aside the level is drawn")
    void sizeMatchesTheShaders() throws IOException {
        String source;
        try (var file = getClass().getResourceAsStream("/assets/litelights/shaders/include/frame.glsl")) {
            source = new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
        String block = source.substring(source.indexOf("uniform LiteFrame {"), source.indexOf("\n};"));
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
        assertEquals(List.of("LiteGridLow", "LiteGridHigh", "LiteGridTable", "LiteGridFootprint", "LiteJitter"), names.subList(names.size() - 5, names.size()));
        assertEquals(FrameUniforms.SIZE, size);
    }
}
