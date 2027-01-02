package com.thenathe.lightwork.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.config.LightworkOptions.Automatic;
import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.RowStatus;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.SettingsStore;
import com.thenathe.lightwork.engine.core.Switch;
import com.thenathe.lightwork.engine.world.WorldRows;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The engine module's settings, which have a part of {@code config/lightwork.json} to themselves, as rows of the one list. One that
 * {@link OptimizationOptions} has no row for gets one here, in the group the engine module gives it.
 */
public final class EngineSettings implements OutsideSettings {
    private static final String PREFIX = "engine.";
    /** Settings of the engine module whose ids are the same in the one list. */
    private static final List<String> UNPREFIXED = List.of("culling.");

    private final SettingsStore store;
    private final Function<String, @Nullable RowStatus> statuses;

    /** @param statuses what an optimization shows, by the engine module's id for it; null for a setting that isn't one */
    EngineSettings(SettingsStore store, Function<String, @Nullable RowStatus> statuses) {
        this.store = store;
        this.statuses = statuses;
    }

    /** Called once from the client entrypoint, when every row is registered. */
    public static void connect() {
        EngineCore engine = EngineCore.get();
        addMissingRows(engine.rows(), engine.store().all(), LightworkConfig.registry());
        LightworkConfig.registry().connect(new EngineSettings(engine.store(), id -> {
            var row = engine.row(id);
            if (row != null) {
                return row.statusOfRow();
            }
            // a detail, but one with an Automatic of its own
            return id.equals(WorldRows.FAST_REGIONS.id()) && !WorldRows.packsRegionsFast() ? new RowStatus.Off() : null;
        }));
    }

    /** The id in the one list. */
    private static String rowId(Setting<?> setting) {
        return UNPREFIXED.stream().anyMatch(setting.id()::startsWith) ? setting.id() : PREFIX + setting.id();
    }

    private static String engineId(String rowId) {
        return rowId.startsWith(PREFIX) ? rowId.substring(PREFIX.length()) : rowId;
    }

    /**
     * Makes a row for every optimization the player can choose, under it one for each of its details, and for every other
     * setting, unless it has one.
     */
    static void addMissingRows(List<Optimization> optimizations, Collection<Setting<?>> settings, OptionRegistry registry) {
        for (Optimization optimization : optimizations) {
            if (!optimization.hasRow()) {
                continue;
            }
            String group = sectionOf(optimization);
            Option<?> row = registry.get(rowId(optimization.setting()));
            if (row == null) {
                Optimization.Place home = optimization.places().isEmpty()
                        ? new Optimization.Place(Pages.OPTIMIZATIONS, group) : optimization.places().getFirst();
                Option.Builder<?, ?, ?> builder = rowFor(optimization.setting()).at(home.page(), home.section());
                if (!home.page().equals(Pages.OPTIMIZATIONS)) {
                    builder.alsoOnOptimizations(group);
                }
                noteOf(optimization).ifPresent(builder::note);
                if (optimization.isAwaitingNumber()) {
                    builder.note(RowNote.WAITS_FOR_TIMING);
                }
                row = registry.register(builder.build());
                nameChoices(row, optimization.setting());
            }
            for (Setting<?> detail : optimization.details()) {
                if (registry.get(rowId(detail)) == null) {
                    Option.Builder<?, ?, ?> builder = rowFor(detail).at(SettingsLayout.homeOf(row), row.section());
                    builder.below(row.id()).enabledWhen(whileOn(row));
                    Option<?> added = registry.register(builder.build());
                    nameChoices(added, detail);
                }
            }
        }
        for (Setting<?> setting : settings) {
            if (registry.get(rowId(setting)) == null) {
                Option<?> added = registry.register(rowFor(setting).at(Pages.OPTIMIZATIONS, "measuring").build());
                nameChoices(added, setting);
            }
        }
    }

    private static String sectionOf(Optimization optimization) {
        return switch (optimization.group()) {
            case RENDERING -> "rendering";
            case SHADOWS_AND_LIGHT -> "shadows_and_light";
            case TERRAIN_AND_CHUNKS -> "terrain_and_chunks";
            case ENTITIES -> "entities";
            case WORLD_AND_MEMORY -> optimization.side() == Optimization.Side.CLIENT ? "memory_and_loading" : "world_and_server";
            case NETWORK -> "network";
            case INTERFACE -> "small_work";
            case TOOLS -> "measuring";
        };
    }

    private static Optional<RowNote> noteOf(Optimization optimization) {
        return switch (optimization.kind()) {
            case EXACT -> Optional.empty();
            case VISUAL -> Optional.of(RowNote.CHANGES_LOOK);
            case BEHAVIOUR -> Optional.of(RowNote.CHANGES_GAMEPLAY);
        };
    }

    private static Option.Builder<?, ?, ?> rowFor(Setting<?> setting) {
        String id = rowId(setting);
        Option.Builder<?, ?, ?> builder = switch (setting.type()) {
            case Setting.Toggle ignored -> BoolOption.builder(id, (Boolean) setting.defaultValue());
            case Setting.Choice<?> choice when setting.defaultValue() instanceof Switch wanted && !choice.options().contains(Switch.AUTOMATIC) ->
                    BoolOption.builder(id, wanted == Switch.ON);
            case Setting.Choice<?> choice when setting.defaultValue() instanceof Switch wanted ->
                    EnumOption.builder(id, Automatic.class, Automatic.valueOf(wanted.name()));
            case Setting.Choice<?> choice -> choiceRow(id, choice, setting.defaultValue());
            case Setting.Whole range -> IntOption.builder(id, (Integer) setting.defaultValue(), range.min(), range.max(), range.step());
            case Setting.Text ignored -> TextOption.builder(id, (String) setting.defaultValue());
        };
        return builder.text(setting.labelKey(), setting.descriptionKey());
    }

    @SuppressWarnings("unchecked")
    private static <E extends Enum<E>> Option.Builder<?, ?, ?> choiceRow(String id, Setting.Choice<?> type, Object defaultValue) {
        E usual = (E) defaultValue;
        EnumOption.Builder<E> builder = EnumOption.builder(id, usual.getDeclaringClass(), usual);
        for (E choice : usual.getDeclaringClass().getEnumConstants()) {
            if (!type.options().contains(choice)) {
                builder.choiceNotBuilt(choice);
            }
        }
        return builder;
    }

    /** The three of every row with Automatic have one translation for all, and a choice of its own has the engine module's. */
    private static void nameChoices(Option<?> row, Setting<?> setting) {
        if (row instanceof EnumOption<?> choice) {
            choice.labels(value -> Component.translatable(value instanceof Automatic
                    ? "lightwork.engine.switch." + EnumOption.storedName(value) : setting.optionKey(value)));
        }
    }

    /** Details only matter while the row above them isn't off. */
    private static Option.Condition whileOn(Option<?> row) {
        return values -> switch (row) {
            case BoolOption toggle -> values.on(toggle);
            case EnumOption<?> choice -> !values.get(choice).name().equals("OFF") && !values.get(choice).name().equals("NONE");
            case IntOption ignored -> true;
            case FloatOption ignored -> true;
            case TextOption ignored -> true;
        };
    }

    @Override
    public Collection<String> ids() {
        return store.all().stream().map(EngineSettings::rowId).toList();
    }

    private Setting<?> setting(String id) {
        Setting<?> setting = store.get(engineId(id));
        if (setting == null) {
            throw new IllegalArgumentException("Lightwork engine has no setting " + id);
        }
        return setting;
    }

    @Override
    public JsonElement value(String id) {
        return value(setting(id));
    }

    private static <T> JsonElement value(Setting<T> setting) {
        return setting.type().write(setting.get());
    }

    @Override
    public JsonElement defaultValue(String id) {
        return defaultValue(setting(id));
    }

    private static <T> JsonElement defaultValue(Setting<T> setting) {
        return setting.type().write(setting.defaultValue());
    }

    @Override
    public void set(String id, JsonElement value) {
        set(setting(id), value);
    }

    /** A row with On and Off is a switch in the list, but a choice in the engine module. */
    private static <T> void set(Setting<T> setting, JsonElement value) {
        boolean isSwitch = value instanceof JsonPrimitive primitive && primitive.isBoolean();
        if (isSwitch && setting.type() instanceof Setting.Choice<?>) {
            value = new JsonPrimitive(value.getAsBoolean() ? "on" : "off");
        }
        setting.set(setting.type().read(value));
    }

    @Override
    public void reset(String id) {
        setting(id).reset();
    }

    @Override
    public RowState state(String id) {
        String chosen = value(id).getAsString();
        boolean isOff = chosen.equals("off") || chosen.equals("false") || chosen.equals("none");
        return switch (statuses.apply(engineId(id))) {
            case RowStatus.HandledBy other -> new RowState.HandledBy(other.modName());
            case RowStatus.WaitingForRestart waiting ->
                    new RowState.RestartNeeded(waiting.willBeOn() ? "lightwork.engine.status.on_after_restart" : "lightwork.engine.status.off_after_restart",
                            waiting.willBeOn());
            case RowStatus.Partly partly -> new RowState.Partly(partly.reason());
            case RowStatus.AwaitingNumber ignored when !isOff -> new RowState.LeftOff("lightwork.engine.status.no_gain_yet");
            case RowStatus.Off ignored when !isOff -> new RowState.LeftOff("lightwork.engine.status.not_needed");
            case RowStatus.Unavailable unavailable -> new RowState.Unavailable(unavailable.reason());
            // nothing to retry, as it stays off until the next start
            case RowStatus.Failed failed when !isOff -> new RowState.Failed(failed.reason(), null);
            case null, default -> RowState.READY;
        };
    }

    @Override
    public void onChange(Consumer<String> listener) {
        store.all().forEach(setting -> setting.onChange(() -> listener.accept(rowId(setting))));
    }

    @Override
    public void save() {
        store.saveIfChanged();
    }
}
