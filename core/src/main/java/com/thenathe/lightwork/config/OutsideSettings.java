package com.thenathe.lightwork.config;

import com.google.gson.JsonElement;
import java.util.Collection;
import java.util.function.Consumer;

/**
 * Settings of a part of the mod that keeps them in a file of its own (the engine module, which also runs on a
 * server without any of this). Their rows are registered here like all others, and once the part is
 * {@link OptionRegistry#connect connected} those rows show, change and reset what it has.
 *
 * <p>Ids are the unified ones, "engine." included. Values are as an option of that kind is saved:
 * true or false for a switch ("on" and "off" are understood too), the name of a choice, or a number.
 */
public interface OutsideSettings {
    /** The ids it has a setting for. Rows it doesn't name stay "not built yet". */
    Collection<String> ids();

    JsonElement value(String id);

    JsonElement defaultValue(String id);

    void set(String id, JsonElement value);

    void reset(String id);

    /** What the row shows; asked for whenever it is drawn. */
    RowState state(String id);

    /** Has {@code listener} told the id of every setting that changes, whoever changed it. */
    void onChange(Consumer<String> listener);

    /** Writes its file if there is anything to write. */
    void save();
}
