package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StandDownTest {
    private static final String THIS = StandDownTest.class.getName();

    @TempDir
    Path folder;

    @Test
    @DisplayName("only for an installed mod")
    void needsTheMod() {
        assertFalse(StandDown.to("lithium", "Lithium").applies(new FakeMods(folder)));
        assertTrue(StandDown.to("lithium", "Lithium").applies(new FakeMods(folder).with("lithium", 1)));
    }

    @Test
    @DisplayName("from a version on, and in all newer ones")
    void lowestVersion() {
        StandDown rule = StandDown.to("c2me", "C2ME").atLeast("4");
        assertFalse(rule.applies(new FakeMods(folder).with("c2me", 3)));
        assertTrue(rule.applies(new FakeMods(folder).with("c2me", 4)));
        assertTrue(rule.applies(new FakeMods(folder).with("c2me", 90)));
    }

    @Test
    @DisplayName("by a class or a method of the mod")
    void probesClasses() {
        FakeMods mods = new FakeMods(folder).with("mod", 1);
        StandDown rule = StandDown.to("mod", "Mod");
        assertTrue(rule.when(Probe.hasClass(THIS)).applies(mods));
        assertFalse(rule.when(Probe.hasClass(THIS + "Gone")).applies(mods));
        assertTrue(rule.when(Probe.hasMethod(THIS, "probesClasses")).applies(mods));
        assertFalse(rule.when(Probe.hasMethod(THIS, "somethingElse")).applies(mods));
        assertFalse(rule.when(Probe.hasClass(THIS)).when(Probe.hasClass(THIS).not()).applies(mods));
    }

    @Test
    @DisplayName("by the mod's config file, or what the mod does without one")
    void probesConfig() throws IOException {
        FakeMods mods = new FakeMods(folder).with("lithium", 1);
        StandDown rule = StandDown.to("lithium", "Lithium").when(Probe.hasProperty("lithium.properties", "mixin.ai", "true", "true"));
        assertTrue(rule.applies(mods));
        Files.writeString(folder.resolve("lithium.properties"), "# comment\nmixin.ai=false\n");
        assertFalse(rule.applies(mods));
    }

    @Test
    @DisplayName("by a value in a JSON or a TOML file")
    void probesValues() throws IOException {
        FakeMods mods = new FakeMods(folder).with("mod", 1);
        StandDown json = StandDown.to("mod", "Mod").when(Probe.hasJsonValue("mod.json", "fast", "true", "true"));
        assertTrue(json.applies(mods));
        Files.writeString(folder.resolve("mod.json"), "{\"INFO\": \"--\", \"other\": 3}");
        assertTrue(json.applies(mods));
        Files.writeString(folder.resolve("mod.json"), "{\"fast\": false}");
        assertFalse(json.applies(mods));
        for (String broken : new String[] {"{\"fast\": ", "[]", "{\"fast\": {}}"}) {
            Files.writeString(folder.resolve("mod.json"), broken);
            assertTrue(json.applies(mods), broken);
        }

        StandDown toml = StandDown.to("mod", "Mod").when(Probe.hasTomlValue("mod.toml", "mode", "DEFAULT", "DEFAULT").not());
        assertFalse(toml.applies(mods));
        Files.writeString(folder.resolve("mod.toml"), "version = 1\n# mode = \"GAP\"\nmode = \"default\"\n\n[table]\nmode = \"GAP\"\n");
        assertFalse(toml.applies(mods));
        Files.writeString(folder.resolve("mod.toml"), "version = 1\nmode = \"GAP\"\nmodeAmount = 2\n");
        assertTrue(toml.applies(mods));
    }

    @Test
    @DisplayName("a mod that can't be looked into keeps the job")
    void givesWayWhenUnsure() {
        StandDown rule = StandDown.to("mod", "Mod").when(mods -> {
            throw new IOException("broken jar");
        });
        assertTrue(rule.applies(new FakeMods(folder).with("mod", 1)));
    }

    @Test
    @DisplayName("the first rule that applies is the one named")
    void namesTheFirst() {
        Optimization row = Optimization.automatic("row").givesWay(StandDown.to("a", "A"), StandDown.to("b", "B"), StandDown.to("c", "C")).build();
        new EngineCore(new FakeMods(folder).with("b", 1).with("c", 1), true, Set.of()).register(row);
        assertEquals(new RowStatus.HandledBy("B"), row.status());
    }
}
