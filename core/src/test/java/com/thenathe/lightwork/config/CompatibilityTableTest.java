package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.gui.ModStatus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Every mod that fabric.mod.json names is explained in docs/COMPATIBILITY.md, and none is asked for by an exact version. */
class CompatibilityTableTest {
    private static final Path ROOT = Path.of(System.getProperty("lightwork.root", ".."));

    private static JsonObject metadata;
    private static String document;

    @BeforeAll
    static void read() throws IOException {
        metadata = JsonParser.parseString(Files.readString(ROOT.resolve("core/src/main/resources/fabric.mod.json"))).getAsJsonObject();
        document = Files.readString(ROOT.resolve("docs/COMPATIBILITY.md"));
    }

    /** Loader leaves the jars of the mods Lightwork was made from out by these, and other mods still look for them. */
    @Test
    void itTakesThePlaceOfTheModsItWasMadeFrom() {
        assertEquals(JsonParser.parseString("[\"litelights\", \"vibrancy_vulkanized\", \"vibrancy\"]"), metadata.get("provides"));
        assertEquals("lightwork", metadata.get("id").getAsString());
    }

    /** The ids in the table under a heading, which are the ones in brackets in its first column. */
    private static Set<String> explained(String list) {
        int start = document.indexOf("### `" + list + "`");
        String table = document.substring(start, document.indexOf("\n#", start + 1));
        Set<String> ids = new TreeSet<>();
        for (String line : table.lines().filter(row -> row.startsWith("| ")).toList()) {
            Matcher id = Pattern.compile("`([a-z0-9_-]+)`").matcher(line.split("\\|")[1]);
            while (id.find()) {
                ids.add(id.group(1));
            }
        }
        return ids;
    }

    @Test
    void whatClashesIsExactlyWhatTheTablesHave() {
        for (String list : new String[] {"breaks", "conflicts"}) {
            assertEquals(new TreeSet<>(metadata.getAsJsonObject(list).keySet()), explained(list), list);
        }
    }

    @Test
    void whatIsSuggestedIsExplained() {
        for (String id : explained("suggests")) {
            assertTrue(metadata.getAsJsonObject("suggests").has(id), id);
        }
    }

    @Test
    void noPartnerIsPinnedToAVersion() {
        for (String list : new String[] {"depends", "breaks", "conflicts", "suggests"}) {
            metadata.getAsJsonObject(list).entrySet().stream().filter(entry -> !entry.getKey().equals("minecraft")).forEach(entry -> {
                String version = entry.getValue().getAsString();
                assertTrue(version.equals("*") || version.startsWith(">="), entry.getKey() + " " + version);
            });
        }
    }

    @Test
    void theAboutPageAgrees() {
        for (ModStatus.Mod mod : ModStatus.MODS) {
            boolean stopsTheGame = metadata.getAsJsonObject("breaks").has(mod.modId());
            assertTrue(!stopsTheGame || mod.group() == ModStatus.Group.NOT_COMPATIBLE, mod.name());
            if (mod.group() == ModStatus.Group.SAME_JOB) {
                assertTrue(metadata.getAsJsonObject("conflicts").has(mod.modId()), mod.name());
            }
        }
    }
}
