package com.thenathe.headroom.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import java.util.zip.CRC32C;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.ShadercIncludeResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The files of {@link KeptShaders}: one for each shader, in a folder for what they were all made with. Folders of anything
 * else are deleted, as is a folder that has grown too large. A file that can't be read counts as none.
 *
 * <p>A file is a checksum of the rest, and then, compressed: how many files the shader includes, the name and hash of each,
 * and the translation.
 */
final class ShaderFiles {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    /** The game with Lightwork has about 700. More of them come with every resource pack that changes shaders. */
    private static final int MOST_FILES = 6000;
    private static final int CHECKSUM_BYTES = Integer.BYTES;

    private final Path folder;
    private volatile boolean isWritable = true;

    private ShaderFiles(Path folder) {
        this.folder = folder;
    }

    static ShaderFiles open(Path parent, String madeWith) {
        Path folder = parent.resolve(madeWith);
        try {
            Files.createDirectories(folder);
            for (Path other : list(parent)) {
                if (!other.equals(folder)) {
                    empty(other);
                    Files.delete(other);
                } else if (list(folder).size() > MOST_FILES) {
                    empty(folder);
                }
            }
        } catch (IOException problem) {
            LOGGER.warn("Couldn't tidy up the shaders that are kept in {}", parent, problem);
        }
        return new ShaderFiles(folder);
    }

    private static List<Path> list(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.toList();
        }
    }

    private static void empty(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return;
        }
        for (Path file : list(folder)) {
            Files.deleteIfExists(file);
        }
    }

    /** A name for all of these together. Each is counted with its length, so that no two lists of texts run into the same. */
    static String key(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).flip());
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /**
     * The key of the text in a {@link ShadercIncludeResult}, or null if it has none. Its {@code content()} would read on to
     * the next zero in memory, and the game's texts don't end with one.
     */
    static @Nullable String keyOfInclude(long result) {
        long content = MemoryUtil.memGetAddress(result + ShadercIncludeResult.CONTENT);
        int length = (int) MemoryUtil.memGetAddress(result + ShadercIncludeResult.CONTENT_LENGTH);
        return content == MemoryUtil.NULL ? null : key(MemoryUtil.memUTF8(content, length));
    }

    /**
     * The translation written under this key, if every file it was made from is still the same.
     *
     * @param hashOfInclude the hash of a file by its name, or null if there is none
     */
    byte @Nullable [] read(String key, UnaryOperator<@Nullable String> hashOfInclude) {
        Path file = folder.resolve(key);
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (NoSuchFileException none) {
            return null;
        } catch (IOException problem) {
            LOGGER.debug("Couldn't read {}", file, problem);
            return null;
        }
        if (bytes.length <= CHECKSUM_BYTES || ByteBuffer.wrap(bytes).getInt() != checksum(bytes, CHECKSUM_BYTES)) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(
                new ByteArrayInputStream(bytes, CHECKSUM_BYTES, bytes.length - CHECKSUM_BYTES)))) {
            for (int left = in.readInt(); left > 0; left--) {
                String include = in.readUTF();
                if (!in.readUTF().equals(hashOfInclude.apply(include))) {
                    return null;
                }
            }
            return in.readNBytes(in.readInt());
        } catch (IOException problem) {
            LOGGER.debug("Couldn't make sense of {}", file, problem);
            return null;
        }
    }

    /** Written beside its place and then moved there, so that nobody ever reads half of it. */
    void write(String key, Map<String, String> includes, byte[] translated) {
        if (!isWritable) {
            return;
        }
        Path unfinished = null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(translated.length / 3);
            bytes.write(new byte[CHECKSUM_BYTES]);
            Deflater fast = new Deflater(Deflater.BEST_SPEED);
            try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes, fast, 8192))) {
                out.writeInt(includes.size());
                for (Map.Entry<String, String> include : new TreeMap<>(includes).entrySet()) {
                    out.writeUTF(include.getKey());
                    out.writeUTF(include.getValue());
                }
                out.writeInt(translated.length);
                out.write(translated);
            } finally {
                fast.end();
            }
            byte[] whole = bytes.toByteArray();
            ByteBuffer.wrap(whole).putInt(checksum(whole, CHECKSUM_BYTES));
            unfinished = Files.createTempFile(folder, "unfinished", null);
            Files.write(unfinished, whole);
            Files.move(unfinished, folder.resolve(key), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException problem) {
            // A full disk or a folder that can't be written to: the game goes on without.
            isWritable = false;
            LOGGER.warn("Couldn't keep a translated shader. No more will be kept until the next start", problem);
            deleteQuietly(unfinished);
        }
    }

    private static void deleteQuietly(@Nullable Path file) {
        try {
            if (file != null) {
                Files.deleteIfExists(file);
            }
        } catch (IOException problem) {
            LOGGER.debug("Couldn't delete {}", file, problem);
        }
    }

    private static int checksum(byte[] bytes, int from) {
        CRC32C checksum = new CRC32C();
        checksum.update(bytes, from, bytes.length - from);
        return (int) checksum.getValue();
    }
}
