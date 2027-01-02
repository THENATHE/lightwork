package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** A part of the mod with a settings file of its own, shown and changed through rows registered here. */
class OutsideSettingsTest {
    private static final class Part implements OutsideSettings {
        private final Map<String, JsonElement> chosen = new HashMap<>();
        private final List<Consumer<String>> listeners = new ArrayList<>();
        private RowState state = RowState.READY;
        private int saves;

        @Override
        public Collection<String> ids() {
            return List.of("lightwork.engine.a", "lightwork.engine.b", "lightwork.engine.unknown");
        }

        @Override
        public JsonElement defaultValue(String id) {
            return new JsonPrimitive(id.equals("lightwork.engine.a") ? "on" : "off");
        }

        @Override
        public JsonElement value(String id) {
            return chosen.getOrDefault(id, defaultValue(id));
        }

        @Override
        public void set(String id, JsonElement value) {
            chosen.put(id, value);
            listeners.forEach(listener -> listener.accept(id));
        }

        @Override
        public void reset(String id) {
            chosen.remove(id);
            listeners.forEach(listener -> listener.accept(id));
        }

        @Override
        public RowState state(String id) {
            return state;
        }

        @Override
        public void onChange(Consumer<String> listener) {
            listeners.add(listener);
        }

        @Override
        public void save() {
            saves++;
        }
    }

    private final OptionRegistry registry = new OptionRegistry();
    private final BoolOption toggle = registry.register(BoolOption.builder("lightwork.engine.a", false).at("optimizations", "test").notBuilt().build());
    private final EnumOption<LightworkOptions.Automatic> choice = registry.register(EnumOption.builder("lightwork.engine.b",
            LightworkOptions.Automatic.class, LightworkOptions.Automatic.AUTOMATIC).at("optimizations", "test").notBuilt().build());
    private final BoolOption unnamed = registry.register(BoolOption.builder("lightwork.engine.c", false).at("optimizations", "test").notBuilt().build());
    private final Part part = new Part();

    @Test
    void rowsAreNotBuiltUntilThePartIsConnected() {
        assertEquals(RowState.NOT_BUILT, toggle.state());
        assertTrue(registry.storedOptions().isEmpty(), "and leave nothing in the file");
        registry.connect(part);
        assertEquals(RowState.READY, toggle.state());
        assertEquals(RowState.NOT_BUILT, unnamed.state(), "the part has no such setting");
        assertTrue(toggle.get(), "its default counts, not the row's");
        assertEquals(LightworkOptions.Automatic.OFF, choice.get());
        assertFalse(toggle.isChanged());
    }

    @Test
    void changesGoBothWaysAndIntoThePartsFile() {
        registry.connect(part);
        toggle.set(false);
        assertEquals(new JsonPrimitive(false), part.chosen.get("lightwork.engine.a"));
        part.set("lightwork.engine.b", new JsonPrimitive("on"));
        assertEquals(LightworkOptions.Automatic.ON, choice.get());
        assertTrue(choice.isChanged());
        choice.reset();
        assertFalse(part.chosen.containsKey("lightwork.engine.b"));
        assertEquals(LightworkOptions.Automatic.OFF, choice.get());
        assertTrue(registry.storedOptions().isEmpty());
        assertTrue(registry.storedAtModDefault().isEmpty());
        registry.saveOutside();
        assertEquals(1, part.saves);
    }

    @Test
    void thePartsStateIsTheRows() {
        registry.connect(part);
        part.state = new RowState.HandledBy("Lithium");
        assertEquals(part.state, toggle.state());
        registry.followDevice(true);
        assertTrue(toggle.get(), "a slow card is the part's own business");
    }
}
