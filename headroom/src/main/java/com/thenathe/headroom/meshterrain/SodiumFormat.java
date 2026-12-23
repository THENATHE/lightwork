package com.thenathe.headroom.meshterrain;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * Whether Sodium still packs its vertices and uniforms the way {@code shared.glsl} and {@code terrain.mesh} read them.
 * Sodium's own shader files say how, so they are compared with the ones those were written for, whatever its version is.
 */
final class SodiumFormat {
    static final String FOLDER = "assets/sodium/shaders/include/";
    /** SHA-256 of each file without its comments and spaces. */
    static final Map<String, String> KNOWN = Map.of(
            "globals.glsl", "2cbed74fa2cf880f5b26b53f26a571b04f4dfb8b2ec1b85da5e17031704d3110",
            "chunk_vertex.glsl", "5e37f118384420581f7b4f152049c0d2037a8a617942b4889620441edec4c1bf");

    private SodiumFormat() {
    }

    /** What is different, or null. */
    static @Nullable String findChange() {
        var sodium = FabricLoader.getInstance().getModContainer("sodium").orElseThrow();
        for (var file : KNOWN.entrySet()) {
            var path = sodium.findPath(FOLDER + file.getKey());
            try (InputStream stream = path.isEmpty() ? null : Files.newInputStream(path.get())) {
                if (stream == null || !file.getValue().equals(hash(new String(stream.readAllBytes(), StandardCharsets.UTF_8)))) {
                    return "Sodium " + sodium.getMetadata().getVersion().getFriendlyString() + " stores its terrain in another way (" + file.getKey() + ")";
                }
            } catch (IOException problem) {
                return "Sodium's " + file.getKey() + " could not be read: " + problem;
            }
        }
        return null;
    }

    static String hash(String source) {
        String code = source.replaceAll("//.*", "").replaceAll("\\s+", "");
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
