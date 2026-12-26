package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thenathe.litelights.LiteLightsClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Every registered option, in registration order, plus the stored values that no registered
 * option has claimed yet.
 *
 * <p>Stored values are kept until something claims them and are written back on every save, so
 * an option from a module that isn't loaded, or from a newer LiteLights, never loses its value.
 * A stored value that can't be read as its option's type is kept too, under "unreadable", and
 * the option starts at its default.
 *
 * <p>An option whose default may change under it ({@link Option#followsDefault()}: with the installed
 * mods, a slow graphics device or a later version) is noted in "installed_mod_defaults" while it
 * sits at its default. A stored value that equals what
 * that note says was a default then, not a choice, and the option keeps this session's default.
 * A stored value without a note (1.3.0 noted nothing) is the player's, even where it equals this
 * session's default, until they change the option.
 *
 * <p>An option registered ahead of its feature ({@link Option#built()}) is only written once it holds
 * something other than its default.
 */
public final class OptionRegistry {

    private final Map<String, Option<?>> options = new LinkedHashMap<>();
    private final Map<String, JsonElement> unclaimed = new LinkedHashMap<>();
    private final Map<String, JsonElement> unreadable = new LinkedHashMap<>();
    /** Values saved at a default that may change, by option id (ConfigFile's "installed_mod_defaults"). */
    private final Map<String, JsonElement> savedAtModDefault = new LinkedHashMap<>();
    /** Options that follow their default but hold a value the file saved as the player's, or that was {@link #choose chosen}. */
    private final Set<String> heldAsSaved = ConcurrentHashMap.newKeySet();
    private final List<Consumer<Option<?>>> listeners = new CopyOnWriteArrayList<>();
    private final List<OutsideSettings> outside = new CopyOnWriteArrayList<>();
    private final AtomicLong changes = new AtomicLong();
    private volatile boolean dirty;

    /** Adds an option and gives it its stored value, if there is one. Ids must be unique. */
    public synchronized <O extends Option<?>> O register(O option) {
        if (options.containsKey(option.id())) {
            throw new IllegalArgumentException("Option " + option.id() + " is registered twice");
        }
        option.attach(this);
        options.put(option.id(), option);
        JsonElement stored = unclaimed.remove(option.id());
        if (stored != null) {
            claim(option, stored);
        }
        return option;
    }

    private void claim(Option<?> option, JsonElement stored) {
        if (option.followsDefault() && stored.equals(savedAtModDefault.get(option.id()))) {
            // Saved at the default it had then: this session's default stands.
            return;
        }
        try {
            option.load(stored);
            if (option.followsDefault()) {
                heldAsSaved.add(option.id());
            }
        } catch (IllegalArgumentException unreadableValue) {
            LiteLightsClient.LOG.warn("Couldn't read the saved value of {} ({}); using the default and keeping the old value in the file",
                    option.id(), unreadableValue.getMessage());
            unreadable.put(option.id(), stored);
        }
    }

    public synchronized Option<?> get(String id) {
        return options.get(id);
    }

    public synchronized List<Option<?>> all() {
        return List.copyOf(options.values());
    }

    /** The rows registered for this page, in that order. What a page really shows is up to {@link SettingsLayout}. */
    public synchronized List<Option<?>> onPage(String page) {
        List<Option<?>> found = new ArrayList<>();
        for (Option<?> option : options.values()) {
            if (option.page().equals(page)) {
                found.add(option);
            }
        }
        return found;
    }

    /** Sets a value as the player's choice: an option that follows its default stays on it, even where it equals the default. */
    public <T> void choose(Option<T> option, T value) {
        option.set(value);
        if (option.followsDefault() && heldAsSaved.add(option.id())) {
            dirty = true;
        }
    }

    /** Whether the option holds a value of the player's rather than following its default. */
    public boolean isChosen(Option<?> option) {
        return option.isChanged() || heldAsSaved.contains(option.id());
    }

    void release(Option<?> option) {
        if (heldAsSaved.remove(option.id())) {
            dirty = true;
        }
    }

    /**
     * Moves an option from one stored value to another, null being its default. One that isn't at
     * {@code from} any more was changed since and stays.
     */
    synchronized void replaceStored(String id, @Nullable JsonElement from, @Nullable JsonElement to) {
        Option<?> option = options.get(id);
        if (option != null) {
            if (from == null ? !isChosen(option) : option.holds(from)) {
                chooseStored(option, to);
            }
        } else if (Objects.equals(unclaimed.get(id), from)) {
            if (to == null) {
                unclaimed.remove(id);
            } else {
                unclaimed.put(id, to);
            }
        }
    }

    /** {@link #choose} with the value as the file has it; null resets the option. */
    <T> void chooseStored(Option<T> option, @Nullable JsonElement stored) {
        if (stored == null) {
            option.reset();
        } else {
            choose(option, option.normalize(option.read(stored)));
        }
    }

    /** Gives every option its default for this graphics device, and moves those that follow it. */
    void followDevice(boolean slow) {
        for (Option<?> option : all()) {
            option.followDevice(slow, heldAsSaved.contains(option.id()));
        }
    }

    /**
     * Connects a part of the mod that keeps settings in a file of its own: its rows can be used from now on,
     * and are saved there and not here.
     */
    public void connect(OutsideSettings source) {
        for (String id : source.ids()) {
            Option<?> option = get(id);
            if (option == null) {
                LiteLightsClient.LOG.warn("There is no row for the setting {}", id);
            } else {
                option.connect(source);
            }
        }
        source.onChange(id -> {
            Option<?> option = get(id);
            if (option != null) {
                option.refresh();
            }
        });
        outside.add(source);
    }

    void saveOutside() {
        outside.forEach(OutsideSettings::save);
    }

    /** Runs after any registered option changes, on the thread that changed it. */
    public void addListener(Consumer<Option<?>> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<Option<?>> listener) {
        listeners.remove(listener);
    }

    /**
     * A number that goes up on every change. A renderer can keep the number its snapshot was
     * built from and rebuild only when this differs, without registering a listener.
     */
    public long changeCount() {
        return changes.get();
    }

    public boolean isDirty() {
        return dirty;
    }

    void markSaved() {
        dirty = false;
    }

    void fireChanged(Option<?> option) {
        changes.incrementAndGet();
        dirty = true;
        heldAsSaved.remove(option.id());
        for (Consumer<Option<?>> listener : listeners) {
            listener.accept(option);
        }
    }

    /** For an option whose value follows something outside the settings, which has changed. There is nothing to save. */
    public void followedChanged(Option<?> option) {
        changes.incrementAndGet();
        listeners.forEach(listener -> listener.accept(option));
    }

    public synchronized int changedCount() {
        int count = 0;
        for (Option<?> option : options.values()) {
            if (option.isChanged()) {
                count++;
            }
        }
        return count;
    }

    /** Puts every registered option back to its default. */
    public void resetAll() {
        for (Option<?> option : all()) {
            option.reset();
        }
    }

    /** Takes the "options", "unreadable" and "installed_mod_defaults" objects of a loaded file. */
    synchronized void acceptStored(JsonObject storedOptions, JsonObject storedUnreadable, JsonObject storedAtModDefault) {
        unclaimed.clear();
        unreadable.clear();
        savedAtModDefault.clear();
        heldAsSaved.clear();
        if (storedAtModDefault != null) {
            storedAtModDefault.entrySet().forEach(entry -> savedAtModDefault.put(entry.getKey(), entry.getValue()));
        }
        if (storedUnreadable != null) {
            storedUnreadable.entrySet().forEach(entry -> unreadable.put(entry.getKey(), entry.getValue()));
        }
        if (storedOptions == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> entry : storedOptions.entrySet()) {
            Option<?> option = options.get(entry.getKey());
            if (option == null) {
                unclaimed.put(entry.getKey(), entry.getValue());
            } else {
                // A value that reads now replaces an unreadable one kept from before.
                unreadable.remove(entry.getKey());
                claim(option, entry.getValue());
            }
        }
    }

    /** Every value to save: registered options first, then values kept for options not registered. */
    synchronized JsonObject storedOptions() {
        JsonObject out = new JsonObject();
        for (Option<?> option : options.values()) {
            if (!option.isOutside() && (option.built() || isChosen(option))) {
                out.add(option.id(), option.writeCurrent());
            }
        }
        unclaimed.forEach((id, value) -> out.add(id, value.deepCopy()));
        return out;
    }

    /**
     * The options at a default that may change (and not held as saved), with that default, and the notes
     * of such options not registered this session, kept as they were.
     */
    synchronized JsonObject storedAtModDefault() {
        JsonObject out = new JsonObject();
        for (Option<?> option : options.values()) {
            if (option.followsDefault() && option.built() && !option.isOutside() && !isChosen(option)) {
                out.add(option.id(), option.writeCurrent());
            }
        }
        savedAtModDefault.forEach((id, value) -> {
            if (!options.containsKey(id)) {
                out.add(id, value.deepCopy());
            }
        });
        return out;
    }

    /**
     * Unreadable values, minus those whose option the player has since changed: once they pick a
     * new value on purpose, the old unreadable one has nothing left to protect.
     */
    synchronized JsonObject storedUnreadable() {
        JsonObject out = new JsonObject();
        unreadable.forEach((id, value) -> {
            Option<?> option = options.get(id);
            if (option == null || !option.isChanged()) {
                out.add(id, value.deepCopy());
            }
        });
        return out;
    }
}
