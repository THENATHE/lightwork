package com.thenathe.vibrancyvulkanized;

import com.google.gson.JsonElement;
import com.thenathe.litelights.api.LightSettings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** The list of settings in core, as far as this module sees it. */
final class FakeLightSettings implements LightSettings {
    final Map<String, JsonElement> defaults = new HashMap<>();
    final Map<String, JsonElement> chosen = new HashMap<>();
    final List<String> read = new ArrayList<>();
    SharedShadows shared = new SharedShadows(1f, 0f, 256, 1f, true, true);
    int saves;
    private final List<Runnable> listeners = new ArrayList<>();

    @Override
    public @Nullable JsonElement value(String id) {
        return chosen.getOrDefault(id, defaults.get(id));
    }

    @Override
    public @Nullable JsonElement defaultValue(String id) {
        return defaults.get(id);
    }

    @Override
    public SharedShadows sharedShadows() {
        return shared;
    }

    @Override
    public void change(Map<String, @Nullable JsonElement> changes) {
        changes.forEach((id, value) -> {
            if (value == null) {
                chosen.remove(id);
            } else {
                chosen.put(id, value);
            }
        });
        saves++;
        tellListeners();
    }

    void tellListeners() {
        listeners.forEach(Runnable::run);
    }

    @Override
    public Screen screen(@Nullable Screen parent) {
        throw new UnsupportedOperationException("there is no game");
    }

    @Override
    public void onChange(Runnable listener) {
        listeners.add(listener);
    }

    @Override
    public void reads(Collection<String> ids) {
        read.addAll(ids);
    }

    @Override
    public void report(Part part, Supplier<PartState> state) {
    }

    @Override
    public void cannotRun(String reason) {
    }

    @Override
    public void built(String rowId) {
    }
}
