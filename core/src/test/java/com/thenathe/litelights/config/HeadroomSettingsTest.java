package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.OptimizationGroup;
import com.thenathe.headroom.core.RowStatus;
import com.thenathe.headroom.core.Setting;
import com.thenathe.headroom.core.SettingsStore;
import com.thenathe.headroom.core.Switch;
import com.thenathe.litelights.config.LiteLightsOptions.Automatic;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Headroom's file through the rows of the one list. */
class HeadroomSettingsTest {
    @TempDir
    Path folder;

    private final OptionRegistry registry = new OptionRegistry();
    private final BoolOption signs = registry.register(BoolOption.builder("headroom.signs", false).at("optimizations", "test").notBuilt().build());
    private final EnumOption<Automatic> cache = registry.register(EnumOption.builder("headroom.cache", Automatic.class, Automatic.OFF)
            .at("optimizations", "test").notBuilt().build());
    private final BoolOption check = registry.register(BoolOption.builder("headroom.check", true).at("optimizations", "test").notBuilt().build());
    private final Map<String, RowStatus> statuses = new HashMap<>();

    private Path file() {
        return folder.resolve("headroom.json");
    }

    private SettingsStore connect() {
        SettingsStore store = new SettingsStore(file());
        store.register(Setting.choice("signs", List.of(Switch.ON, Switch.OFF), Switch.ON));
        store.register(Setting.choice("cache", Switch.AUTOMATIC));
        store.register(Setting.toggle("check", false));
        registry.connect(new HeadroomSettings(store, statuses::get));
        return store;
    }

    private JsonObject saved() throws IOException {
        return JsonParser.parseString(Files.readString(file())).getAsJsonObject().getAsJsonObject("settings");
    }

    @Test
    void rowsShowWhatHeadroomsFileHas() throws IOException {
        Files.writeString(file(), "{\"schema\": 1, \"settings\": {\"signs\": \"off\", \"check\": true}}");
        connect();
        assertFalse(signs.get());
        assertTrue(signs.isChanged(), "it is on by default in Headroom");
        assertEquals(Automatic.AUTOMATIC, cache.get());
        assertTrue(check.get());
    }

    @Test
    void changesAreSavedInHeadroomsFile() throws IOException {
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
    void rowsSayWhatHeadroomSays() {
        connect();
        assertEquals(RowState.READY, check.state());
        statuses.put("signs", new RowStatus.HandledBy("Lithium"));
        assertEquals(new RowState.HandledBy("Lithium"), signs.state());
        statuses.put("signs", new RowStatus.WaitingForRestart(true));
        assertEquals(new RowState.RestartNeeded("headroom.status.on_after_restart"), signs.state());
        statuses.put("signs", new RowStatus.Failed("its patches were not loaded"));
        assertEquals(new RowState.Unavailable("its patches were not loaded"), signs.state());
        statuses.put("signs", new RowStatus.AwaitingNumber());
        assertEquals(RowState.READY, signs.state());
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
        HeadroomSettings.addMissingRows(List.of(known, added), store.all(), registry);
        registry.connect(new HeadroomSettings(store, statuses::get));

        Option<?> culling = registry.get("culling.made_up");
        assertEquals(Pages.VEGETATION, SettingsLayout.homeOf(culling), "its id is the same in both files");
        assertTrue(SettingsLayout.pagesOf(culling).contains(Pages.OPTIMIZATIONS));
        assertEquals(Pages.OPTIMIZATIONS, SettingsLayout.homeOf(registry.get("headroom.loose")));

        List<String> underSigns = SettingsLayout.placedOn(Pages.OPTIMIZATIONS, registry).stream().map(Option::id).toList();
        assertEquals(underSigns.indexOf("headroom.signs") + 1, underSigns.indexOf("headroom.signs.margin"), underSigns.toString());
        assertTrue(registry.get("headroom.signs.margin").active());
        signs.set(false);
        assertFalse(registry.get("headroom.signs.margin").active(), "a detail waits for its switch");
        assertFalse(loose.get());

        int rows = registry.all().size();
        HeadroomSettings.addMissingRows(List.of(known, added), store.all(), registry);
        assertEquals(rows, registry.all().size());
    }
}
