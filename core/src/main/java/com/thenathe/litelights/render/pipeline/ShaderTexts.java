package com.thenathe.litelights.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.ShadercIncludeResult;

/**
 * Tells by their text whether a pipeline's shaders are the ones it had in another session: a hash of all that they and the
 * files they include say. For as long as one set of shaders is loaded, on any thread.
 */
final class ShaderTexts {
    private static final Pattern INCLUDE = Pattern.compile("^\\s*#\\s*include\\s*[<\"]([^>\"]+)[>\"]", Pattern.MULTILINE);
    private static final int DIGITS = 32;

    private final ShaderSource shaders;
    private final Map<String, String> known = new ConcurrentHashMap<>();

    ShaderTexts(ShaderSource shaders) {
        this.shaders = shaders;
    }

    boolean isOf(ShaderSource shaders) {
        return this.shaders == shaders;
    }

    String hash(RenderPipeline pipeline) {
        StringBuilder all = new StringBuilder();
        new TreeMap<>(pipeline.getShaders()).forEach((type, shader) -> all.append(type).append(' ').append(hash(shader, type)).append('\n'));
        return digest(all.toString());
    }

    private String hash(Identifier shader, ShaderType type) {
        return known.computeIfAbsent(type + " " + shader, key -> {
            String text = shaders.getShader(shader, type);
            Map<String, String> files = new LinkedHashMap<>();
            addIncludes(files, text);
            StringBuilder all = new StringBuilder().append(text).append('\n');
            files.forEach((name, included) -> all.append(name).append('\n').append(included).append('\n'));
            return digest(all.toString());
        });
    }

    /** Also those in parts that the defines leave out. */
    private void addIncludes(Map<String, String> files, @Nullable String text) {
        if (text == null) {
            return;
        }
        for (Matcher include = INCLUDE.matcher(text); include.find();) {
            String name = include.group(1);
            if (!files.containsKey(name)) {
                String included = read(name);
                files.put(name, String.valueOf(included));
                addIncludes(files, included);
            }
        }
    }

    /** By its length: the texts the game passes to the compiler don't end with a zero. */
    private @Nullable String read(String name) {
        Identifier id = Identifier.tryParse(name);
        ShaderSource.CachedIncludeSource include = id == null ? null : shaders.getInclude(id);
        if (include == null) {
            return null;
        }
        long content = MemoryUtil.memGetAddress(include.includeResultPtr() + ShadercIncludeResult.CONTENT);
        int length = (int) MemoryUtil.memGetAddress(include.includeResultPtr() + ShadercIncludeResult.CONTENT_LENGTH);
        return content == MemoryUtil.NULL ? null : MemoryUtil.memUTF8(content, length);
    }

    private static String digest(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, DIGITS);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
