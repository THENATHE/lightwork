package com.thenathe.litelights;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The finished jar carries the licence of everything borrowed. {@code docs/borrowed.json} lists the works whose
 * code or textures are in the mod; the MIT licence asks that the copyright line and the permission text go with each
 * work under it.
 */
class BorrowedWorkTest {
    private static final Path ROOT = Path.of(System.getProperty("lightwork.root"));
    private static final String PERMISSION = "Permission is hereby granted, free of charge, to any person obtaining a copy";

    private static ZipFile jar;

    @BeforeAll
    static void openJar() throws IOException {
        jar = new ZipFile(System.getProperty("lightwork.jar"));
    }

    @AfterAll
    static void closeJar() throws IOException {
        jar.close();
    }

    @Test
    void theNoticesShipAsTheyAreInTheRepository() throws IOException {
        for (String file : List.of("LICENSE", "THIRD-PARTY-NOTICES.md", "CREDITS.md", "licenses/vibrancy-LICENSE.txt")) {
            assertEquals(Files.readString(ROOT.resolve(file)), text("META-INF/" + file), file);
        }
    }

    @Test
    void theLicenceNamesBothAuthors() throws IOException {
        String licence = text("META-INF/LICENSE");
        assertTrue(licence.contains("Copyright (c) 2026 THENATHE"));
        assertTrue(licence.contains("Copyright (c) 2026 The Typhothanian"));
        assertTrue(licence.contains(PERMISSION));
    }

    @Test
    void everyBorrowedWorkHasItsNotice() throws IOException {
        String notices = text("META-INF/THIRD-PARTY-NOTICES.md");
        String credits = text("META-INF/CREDITS.md");
        JsonArray works = JsonParser.parseString(Files.readString(ROOT.resolve("docs/borrowed.json"))).getAsJsonArray();
        assertTrue(works.size() >= 8, "the borrowed works are listed");
        for (JsonElement element : works) {
            JsonObject work = element.getAsJsonObject();
            String name = work.get("name").getAsString();
            String licence = work.get("licence").getAsString();
            int section = notices.indexOf("\n### " + name);
            assertTrue(section >= 0, name + " has a section in THIRD-PARTY-NOTICES.md");
            int next = notices.indexOf("\n### ", section + 1);
            String notice = next < 0 ? notices.substring(section) : notices.substring(section, next);
            assertTrue(notice.contains(licence), name + "'s licence");
            String licenceFile = text(work.get("licenceFile").getAsString());
            if (licence.equals("MIT")) {
                String copyright = work.get("copyright").getAsString();
                assertTrue(notice.contains(copyright), name + "'s copyright line");
                assertTrue(notice.contains(PERMISSION), name + "'s permission text");
                assertTrue(licenceFile.contains(copyright), name + "'s licence file");
            } else {
                assertTrue(licenceFile.contains(licence), name + "'s licence file");
            }
            assertTrue(notice.contains(work.get("source").getAsString()), name + "'s link");
            assertTrue(credits.contains(name), name + " is in CREDITS.md");
            for (JsonElement path : work.getAsJsonArray("paths")) {
                assertTrue(ships(path.getAsString()), name + ": " + path.getAsString() + " is not in the jar, so docs/borrowed.json is out of date");
            }
        }
    }

    private static boolean ships(String path) {
        return jar.stream().map(ZipEntry::getName).anyMatch(name -> path.endsWith("/") ? name.startsWith(path) : name.equals(path));
    }

    private static String text(String entry) throws IOException {
        ZipEntry found = jar.getEntry(entry);
        assertNotNull(found, entry + " is not in the jar");
        return new String(jar.getInputStream(found).readAllBytes(), StandardCharsets.UTF_8);
    }
}
