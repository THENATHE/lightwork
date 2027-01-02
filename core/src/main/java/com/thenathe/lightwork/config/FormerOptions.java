package com.thenathe.lightwork.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.api.FormerNames;
import com.thenathe.lightwork.overlays.pack.GeneratedPack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gives what the game's own files keep of Lightwork its present name: in options.txt the keys a player chose and the place of
 * the generated overlays among the resource packs, and in debug-profile.json whether they see the lighting's lines with F3.
 * It has to be done before the game reads those files, or it would save them again without the choice.
 */
public final class FormerOptions {
    private static final Logger LOG = LoggerFactory.getLogger("Lightwork");
    private static final String KEY = "key_";
    private static final String FORMER_OVERLAYS = "\"litelights/overlays\"";

    private FormerOptions() {
    }

    public static void rename(Path gameFolder) {
        Path options = gameFolder.resolve("options.txt");
        try {
            if (Files.isRegularFile(options)) {
                List<String> lines = Files.readAllLines(options);
                List<String> renamed = renamed(lines);
                if (!renamed.equals(lines)) {
                    replace(options, String.join("\n", renamed) + "\n");
                }
            }
        } catch (IOException failure) {
            LOG.warn("Couldn't rename the keys in {}, they start at their defaults", options, failure);
        }
        Path debugProfile = gameFolder.resolve("debug-profile.json");
        try {
            if (Files.isRegularFile(debugProfile)
                    && JsonParser.parseString(Files.readString(debugProfile)) instanceof JsonObject profile && renameDebugEntries(profile)) {
                replace(debugProfile, profile.toString());
            }
        } catch (IOException | JsonParseException failure) {
            LOG.warn("Couldn't rename the debug options in {}", debugProfile, failure);
        }
    }

    private static void replace(Path file, String content) throws IOException {
        Path written = file.resolveSibling(file.getFileName() + ".lightwork");
        Files.writeString(written, content);
        Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The entries a player has put together for F3, by their ids. Whether any had a former one. */
    private static boolean renameDebugEntries(JsonObject profile) {
        if (!(profile.get("custom") instanceof JsonObject entries)) {
            return false;
        }
        boolean isRenamed = false;
        for (String id : List.copyOf(entries.keySet())) {
            Identifier entry = Identifier.tryParse(id);
            if (entry != null && !FormerNames.current(entry).equals(entry)) {
                JsonElement status = entries.remove(id);
                String now = FormerNames.current(entry).toString();
                if (!entries.has(now)) {
                    entries.add(now, status);
                }
                isRenamed = true;
            }
        }
        return isRenamed;
    }

    static List<String> renamed(List<String> lines) {
        Set<String> present = new HashSet<>();
        lines.forEach(line -> present.add(name(line)));
        List<String> renamed = new ArrayList<>(lines.size());
        for (String line : lines) {
            String name = name(line);
            if (name.startsWith("resourcePacks") || name.startsWith("incompatibleResourcePacks")) {
                renamed.add(line.replace(FORMER_OVERLAYS, '"' + GeneratedPack.ID + '"'));
                continue;
            }
            String now = name.startsWith(KEY) ? KEY + FormerNames.textKey(name.substring(KEY.length())) : name;
            if (now.equals(name)) {
                renamed.add(line);
            } else if (!present.contains(now)) {
                renamed.add(now + line.substring(name.length()));
            }
        }
        return renamed;
    }

    private static String name(String line) {
        int colon = line.indexOf(':');
        return colon < 0 ? line : line.substring(0, colon);
    }
}
