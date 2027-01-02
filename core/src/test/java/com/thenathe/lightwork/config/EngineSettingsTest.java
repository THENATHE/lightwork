package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.config.LightworkOptions.Automatic;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.RowStatus;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.SettingsStore;
import com.thenathe.lightwork.engine.core.Switch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The engine module's file through the rows of the one list. */
class EngineSettingsTest {
    @TempDir
    Path folder;

    private final OptionRegistry registry = new OptionRegistry();
    private final BoolOption signs = registry.register(BoolOption.builder("engine.signs", false).at("optimizations", "test").notBuilt().build());
    private final EnumOption<Automatic> cache = registry.register(EnumOption.builder("engine.cache", Automatic.class, Automatic.OFF)
            .at("optimizations", "test").notBuilt().build());
    private final BoolOption check = registry.register(BoolOption.builder("engine.check", true).at("optimizations", "test").notBuilt().build());
    private final Map<String, RowStatus> statuses = new HashMap<>();

    private Path file() {
        return folder.resolve("lightwork.json");
    }

    private SettingsStore connect() {
        SettingsStore store = new SettingsStore(file());
        store.register(Setting.choice("signs", List.of(Switch.ON, Switch.OFF), Switch.ON));
        store.register(Setting.choice("cache", Switch.AUTOMATIC));
        store.register(Setting.toggle("check", false));
        registry.connect(new EngineSettings(store, statuses::get));
        return store;
    }

    private JsonObject saved() throws IOException {
        return JsonParser.parseString(Files.readString(file())).getAsJsonObject().getAsJsonObject("engine").getAsJsonObject("settings");
    }

    @Test
    void rowsShowWhatTheFileHas() throws IOException {
        Files.writeString(file(), "{\"schema\": 16, \"engine\": {\"settings\": {\"signs\": \"off\", \"check\": true}}}");
        connect();
        assertFalse(signs.get());
        assertTrue(signs.isChanged(), "it is on by default in Lightwork engine");
        assertEquals(Automatic.AUTOMATIC, cache.get());
        assertTrue(check.get());
    }

    @Test
    void changesAreSavedInTheEnginesPart() throws IOException {
        SettingsStore store = connect();
        signs.set(false);
        cache.set(Automatic.ON);
        check.set(true);
        assertEquals(Switch.OFF, store.get("signs").get());
        registry.saveOutside();
        assertEquals(JsonParser.parseString("{\"signs\": \"off\", \"cache\": \"on\", \"check\": true}"), saved());

        registry.resetAll();
        registry.saveOutside();
        assertEquals(new JsonObject(), saved());
        assertTrue(signs.get());
    }

    @Test
    void rowsSayWhatEngineSays() {
        connect();
        assertEquals(RowState.READY, check.state());
        statuses.put("signs", new RowStatus.HandledBy("Lithium"));
        assertEquals(new RowState.HandledBy("Lithium"), signs.state());
        statuses.put("signs", new RowStatus.WaitingForRestart(true));
        assertEquals(new RowState.RestartNeeded("lightwork.engine.status.on_after_restart", true), signs.state());
        statuses.put("signs", new RowStatus.Failed("its patches were not loaded"));
        assertEquals(new RowState.Failed("its patches were not loaded", null), signs.state());
        assertEquals(RowOutcome.FAILED, RowOutcome.of(signs));
        assertTrue(signs.editable(), "it can still be turned off");
        signs.set(false);
        assertEquals(RowState.READY, signs.state(), "off by hand, so it is no news that it doesn't run");
        signs.set(true);
        statuses.put("signs", new RowStatus.Partly("only the near ones"));
        assertEquals(new RowState.Partly("only the near ones"), signs.state());
        assertEquals(RowOutcome.PARTLY, RowOutcome.of(signs));
        statuses.put("signs", new RowStatus.Unavailable("the graphics card lacks it"));
        assertEquals(new RowState.Unavailable("the graphics card lacks it"), signs.state());
        assertEquals(RowOutcome.NOT_WORKING, RowOutcome.of(signs));
    }

    @Test
    void automaticSaysWhatItComesTo() {
        connect();
        assertEquals(RowOutcome.RUNNING, RowOutcome.of(cache));
        statuses.put("cache", new RowStatus.AwaitingNumber());
        assertEquals(new RowState.LeftOff("lightwork.engine.status.no_gain_yet"), cache.state());
        assertEquals(RowOutcome.LEFT_OFF, RowOutcome.of(cache));
        assertTrue(cache.editable());
        cache.set(Automatic.OFF);
        assertEquals(RowState.READY, cache.state());
        assertEquals(RowOutcome.AS_SET, RowOutcome.of(cache));
        cache.set(Automatic.AUTOMATIC);
        statuses.put("cache", new RowStatus.HandledBy("Lithium"));
        assertEquals(RowOutcome.LEFT_OFF, RowOutcome.of(cache));
        statuses.put("cache", new RowStatus.WaitingForRestart(false));
        assertEquals(RowOutcome.OFF_AFTER_RESTART, RowOutcome.of(cache));
        statuses.put("cache", new RowStatus.On());
        cache.set(Automatic.ON);
        assertEquals(RowOutcome.AS_SET, RowOutcome.of(cache), "on by hand and working says nothing more");
    }

    @Test
    void whatHasNoRowGetsOne() {
        SettingsStore store = new SettingsStore(file());
        Setting<Integer> margin = store.register(Setting.whole("signs.margin", 4, 0, 16, 1));
        Setting<Boolean> loose = store.register(Setting.toggle("loose", false));
        Optimization known = Optimization.onOff("signs", true).in(OptimizationGroup.ENTITIES).with(margin).build();
        Optimization added = Optimization.automatic("culling.made_up").in(OptimizationGroup.TERRAIN_AND_CHUNKS)
                .alsoOn(Pages.VEGETATION, "leaves").build();
        store.register(known.setting());
        store.register(added.setting());
        EngineSettings.addMissingRows(List.of(known, added), store.all(), registry);
        registry.connect(new EngineSettings(store, statuses::get));

        Option<?> culling = registry.get("culling.made_up");
        assertEquals(Pages.VEGETATION, SettingsLayout.homeOf(culling), "its id is the same in both files");
        assertTrue(SettingsLayout.pagesOf(culling).contains(Pages.OPTIMIZATIONS));
        assertEquals(Pages.OPTIMIZATIONS, SettingsLayout.homeOf(registry.get("engine.loose")));

        List<String> underSigns = SettingsLayout.placedOn(Pages.OPTIMIZATIONS, registry).stream().map(Option::id).toList();
        assertEquals(underSigns.indexOf("engine.signs") + 1, underSigns.indexOf("engine.signs.margin"), underSigns.toString());
        assertTrue(registry.get("engine.signs.margin").active());
        signs.set(false);
        assertFalse(registry.get("engine.signs.margin").active(), "a detail waits for its switch");
        assertFalse(loose.get());

        int rows = registry.all().size();
        EngineSettings.addMissingRows(List.of(known, added), store.all(), registry);
        assertEquals(rows, registry.all().size());
    }
}
