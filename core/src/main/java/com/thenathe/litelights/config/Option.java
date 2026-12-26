package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * One setting: an id, where it sits in the screen, its default and its current value.
 *
 * <p>Values are safe to read from any thread. Setting a value runs the option's listeners and the
 * registry's listeners on the thread that set it (the render thread when it comes from the
 * settings screen); listeners only run when the value really changed.
 *
 * @param <T> the value type: Boolean, an enum, Integer, Float or a text
 */
public abstract sealed class Option<T> permits BoolOption, EnumOption, IntOption, FloatOption, TextOption {
    private final String id;
    private final String page;
    private final String section;
    private final Cost cost;
    private final Feature feature;
    private final String labelKey;
    private final String descriptionKey;
    private final String creditKey;
    private final String tagKey;
    private final String lockedTagKey;
    private final @Nullable Condition otherLockWhen;
    private final @Nullable String otherLockedTagKey;
    private final BoolOption needs;
    private final Condition enabledWhen;
    private final BooleanSupplier shownWhen;
    private final boolean defaultFollowsInstalledMods;
    private final boolean followsDefault;
    private final @Nullable T slowDefault;
    private volatile T usualDefault;
    private final Set<RequiredMod> requiredMods;
    private final @Nullable Condition forcedWhen;
    private final @Nullable Supplier<T> forcedValue;
    private final @Nullable String forcedTagKey;
    private final Set<RowNote> notes;
    private final @Nullable Supplier<@Nullable Component> detail;
    private final boolean isSetOnRelease;
    private final @Nullable String optimizationsSection;
    private final @Nullable String belowId;
    private final List<ValueListener<T>> listeners = new CopyOnWriteArrayList<>();
    private volatile T value;
    private volatile T defaultValue;
    private volatile boolean built;
    private volatile @Nullable OutsideSettings outside;
    private volatile @Nullable String otherMod;
    private volatile OptionRegistry registry;
    private volatile Set<Option<?>> dependencies;
    private volatile Set<Option<?>> conditionReads;

    /** Told the old and new value after a change. */
    @FunctionalInterface
    public interface ValueListener<T> {
        void changed(T oldValue, T newValue);
    }

    /**
     * When a row matters, worked out from other options' values. It reads them through
     * {@code values}, never directly, so a screen holding changes back (Sodium's, until Apply) can
     * ask it about those.
     */
    @FunctionalInterface
    public interface Condition {
        boolean holds(OptionValues values);
    }

    protected Option(Builder<T, ?, ?> builder) {
        this.id = Objects.requireNonNull(builder.id, "id");
        this.page = Objects.requireNonNull(builder.page, "page of " + builder.id);
        this.section = Objects.requireNonNull(builder.section, "section of " + builder.id);
        this.cost = builder.cost;
        this.feature = Feature.of(builder.featureId != null ? builder.featureId : builder.id);
        this.labelKey = builder.labelKey != null ? builder.labelKey : "litelights.option." + builder.id;
        this.descriptionKey = builder.descriptionKey != null ? builder.descriptionKey : labelKey + ".description";
        this.creditKey = builder.creditKey;
        this.tagKey = builder.tagKey;
        this.lockedTagKey = builder.lockedTagKey;
        this.otherLockWhen = builder.otherLockWhen;
        this.otherLockedTagKey = builder.otherLockedTagKey;
        this.needs = builder.needs;
        this.enabledWhen = builder.enabledWhen;
        this.shownWhen = builder.shownWhen;
        this.defaultFollowsInstalledMods = builder.defaultFollowsInstalledMods;
        this.followsDefault = builder.followsDefault || builder.slowDefault != null || !builder.built;
        this.slowDefault = builder.slowDefault;
        this.usualDefault = builder.defaultValue;
        this.requiredMods = Set.copyOf(builder.requiredMods);
        this.forcedWhen = builder.forcedWhen;
        this.forcedValue = builder.forcedValue;
        this.forcedTagKey = builder.forcedTagKey;
        this.notes = Set.copyOf(builder.notes);
        this.detail = builder.detail;
        this.isSetOnRelease = builder.isSetOnRelease;
        this.optimizationsSection = builder.optimizationsSection;
        this.belowId = builder.belowId;
        this.built = builder.built;
        this.defaultValue = builder.defaultValue;
        this.value = builder.defaultValue;
    }

    /** Called once the subclass has checked the default, so the default is always a legal value. */
    protected final void checkDefault() {
        if (!Objects.equals(normalize(defaultValue), defaultValue)) {
            throw new IllegalArgumentException(id + ": default " + defaultValue + " is outside the option's range or step");
        }
        if (slowDefault != null && !Objects.equals(normalize(slowDefault), slowDefault)) {
            throw new IllegalArgumentException(id + ": default for slow devices " + slowDefault + " is outside the option's range or step");
        }
    }

    public String id() {
        return id;
    }

    /** The id of the settings page this option is on. */
    public String page() {
        return page;
    }

    /**
     * The section within the page; the caption's translation key is {@code litelights.section.<section>}.
     * A section with a slash is a sub-section ({@link Pages#parentSection}).
     */
    public String section() {
        return section;
    }

    public T defaultValue() {
        return defaultValue;
    }

    public Cost cost() {
        return cost;
    }

    public Feature feature() {
        return feature;
    }

    public String labelKey() {
        return labelKey;
    }

    public String descriptionKey() {
        return descriptionKey;
    }

    /** The translation key of the row's credit, shown by the heart beside its name, or null for none. */
    public String creditKey() {
        return creditKey;
    }

    /** The translation key of a small tag shown on the row, such as "Experimental", or null for none. */
    public String tagKey() {
        return tagKey;
    }

    /** The tag shown instead while the row is greyed out, saying why (such as "Layered clouds only"), or null. */
    public String lockedTagKey() {
        return otherLockWhen != null && otherLockWhen.holds(OptionValues.LIVE) ? otherLockedTagKey : lockedTagKey;
    }

    /** A switch that must be on for this option to matter (bloom intensity needs bloom), or null. */
    public BoolOption needs() {
        return needs;
    }

    /**
     * Whether the option matters right now: its {@link #needs()} switch is on and any other
     * condition holds. The screen greys the row out otherwise; the value is kept either way.
     */
    public boolean active() {
        return active(OptionValues.LIVE);
    }

    /** {@link #active()} with the other options' values read from {@code values}. */
    public boolean active(OptionValues values) {
        return (needs == null || values.on(needs) && needs.active(values)) && conditionHolds(values);
    }

    /** The {@code enabledWhen} condition alone, without the {@link #needs()} switch. */
    public boolean conditionHolds() {
        return conditionHolds(OptionValues.LIVE);
    }

    public boolean conditionHolds(OptionValues values) {
        return enabledWhen == null || enabledWhen.holds(values);
    }

    /**
     * Every other option {@link #active(OptionValues)} reads: the {@link #needs()} switch, what that
     * switch itself depends on, and what the condition reads. Found once, by trying the condition
     * on those options' values ({@link OptionValues#readBy}).
     */
    public Set<Option<?>> dependencies() {
        Set<Option<?>> found = dependencies;
        if (found == null) {
            Set<Option<?>> read = new LinkedHashSet<>(OptionValues.readBy(this::active));
            read.remove(this);
            found = Set.copyOf(read);
            dependencies = found;
        }
        return found;
    }

    /**
     * The options the {@code enabledWhen} condition alone reads, without the {@link #needs()}
     * switch: what a search names when the condition keeps the row off its page. Found once, as
     * {@link #dependencies()} is.
     */
    public Set<Option<?>> conditionReads() {
        Set<Option<?>> found = conditionReads;
        if (found == null) {
            Set<Option<?>> read = new LinkedHashSet<>(OptionValues.readBy(this::conditionHolds));
            read.remove(this);
            found = Set.copyOf(read);
            conditionReads = found;
        }
        return found;
    }

    /** Whether the row is shown at all right now (grading sliders only show for the edited time of day). */
    public boolean shown() {
        return shownWhen == null || shownWhen.getAsBoolean();
    }

    /**
     * Whether the default depends on which mods are installed (Grass on all sides, on beside
     * LambdaBetterGrass). A value saved at that default isn't the player's choice: the file notes
     * it (ConfigFile, "installed_mod_defaults"), and the next session takes its own default
     * instead, so the row follows the mod being added or removed until the player picks a value.
     */
    public boolean defaultFollowsInstalledMods() {
        return defaultFollowsInstalledMods;
    }

    /**
     * Whether the default may still change under the option: with the installed mods, with a slow
     * graphics device, or in a later version. As with {@link #defaultFollowsInstalledMods()}, the
     * file notes a value saved at such a default, so the option follows it until the player picks one.
     */
    public boolean followsDefault() {
        return followsDefault || defaultFollowsInstalledMods;
    }

    /** The default on slow graphics devices ({@link DeviceTier}) where it is another one, or null. */
    public @Nullable T slowDefault() {
        return slowDefault;
    }

    /** Takes the default for slow devices, or the usual one, and the value with it unless {@code held}. */
    final void followDevice(boolean slow, boolean held) {
        if (isOutside()) {
            return;
        }
        T newDefault = slow && slowDefault != null ? slowDefault : usualDefault;
        T oldDefault = defaultValue;
        if (Objects.equals(newDefault, oldDefault)) {
            return;
        }
        defaultValue = newDefault;
        if (!held && Objects.equals(value, oldDefault)) {
            set(newDefault);
        }
    }

    /**
     * What the row shows besides its value, and whether it can be used: not while its feature isn't
     * built, a mod it needs is missing or the game doesn't draw on Vulkan, and otherwise as its
     * feature reports. A row another setting decides ({@link #forced()}) says so.
     */
    public RowState state() {
        if (!built) {
            return RowState.NOT_BUILT;
        }
        for (RequiredMod mod : requiredMods) {
            if (!mod.installed()) {
                return new RowState.Unavailable(mod.reasonKey());
            }
        }
        OutsideSettings source = outside;
        if (source != null) {
            return source.state(id);
        }
        if (VulkanOnly.switchedOff()) {
            return new RowState.Unavailable("litelights.unavailable.needs_vulkan");
        }
        String handler = otherMod;
        if (handler != null) {
            return new RowState.HandledBy(handler);
        }
        if (forced()) {
            return new RowState.Forced(forcedTagKey);
        }
        return feature.state();
    }

    /**
     * Whether the row's control can be used. With another mod doing the same as Automatic, On still
     * has ours do it.
     */
    public boolean editable() {
        RowState state = state();
        return state.editable() || state instanceof RowState.HandledBy && hasAutomatic();
    }

    /** Whether the row has Automatic, On and Off. */
    public boolean hasAutomatic() {
        return defaultValue instanceof LiteLightsOptions.Automatic;
    }

    /** Leaves what the option is for to an installed mod until the game is closed. The saved value stays. */
    void leaveTo(@Nullable String modName) {
        otherMod = modName;
    }

    /** Whether an installed mod does this instead ({@link MatchingMods}), so that ours has to stay off. */
    public boolean isLeftToAnotherMod() {
        return otherMod != null;
    }

    /** Whether what the option sets exists. One registered ahead of its feature is unavailable until {@link #markBuilt()}. */
    public boolean built() {
        return built;
    }

    /** Whether the feature exists and the mods it needs are installed, whatever its state is right now. */
    public boolean available() {
        return built && requiredMods.stream().allMatch(RequiredMod::installed);
    }

    /** From the feature's owner, once it can be used. */
    public void markBuilt() {
        built = true;
    }

    /** The mods the option does nothing without. */
    public Set<RequiredMod> requiredMods() {
        return requiredMods;
    }

    /** Whether the row is left off its page because a mod it needs isn't there; a search still finds it. */
    public boolean hiddenWithoutItsMod() {
        return requiredMods.stream().anyMatch(mod -> mod.hidesRows() && !mod.installed());
    }

    /** What the row says about itself in tags, such as that it changes the look. */
    public Set<RowNote> notes() {
        return notes;
    }

    /** A line under the row, asked for every time the row is drawn, or null for none. */
    public @Nullable Component detail() {
        return detail == null ? null : detail.get();
    }

    /** Whether a slider only sets the value once it is let go, because each change has maps drawn or light worked out anew. */
    public boolean isSetOnRelease() {
        return isSetOnRelease;
    }

    /** The group on the Optimizations page that lists the row as well, for one that isn't written down in {@link SettingsLayout}, or null. */
    @Nullable String optimizationsSection() {
        return optimizationsSection;
    }

    /** The option whose row this one goes under on every page that lists it, or null. */
    @Nullable Option<?> above() {
        return belowId == null || registry == null ? null : registry.get(belowId);
    }

    /** Whether another setting decides the value for now. The row shows {@link #effective()} and can't be changed. */
    public boolean forced() {
        return forced(OptionValues.LIVE);
    }

    public boolean forced(OptionValues values) {
        return forcedWhen != null && forcedWhen.holds(values);
    }

    /** What is in effect: the saved value, unless another setting forces one. The saved one is kept for when it doesn't. */
    public T effective() {
        return effective(OptionValues.LIVE);
    }

    public T effective(OptionValues values) {
        return forced(values) ? forcedValue.get() : values.get(this);
    }

    public T get() {
        return value;
    }

    /** Sets the value, after clamping and snapping it into range. */
    public void set(T newValue) {
        T normalized = normalize(Objects.requireNonNull(newValue, "value"));
        T old = value;
        if (Objects.equals(old, normalized)) {
            return;
        }
        value = normalized;
        OutsideSettings source = outside;
        if (source != null) {
            source.set(id, write(normalized));
        }
        for (ValueListener<T> listener : listeners) {
            listener.changed(old, normalized);
        }
        OptionRegistry owner = registry;
        if (owner != null) {
            owner.fireChanged(this);
        }
    }

    /** Back to the default, and following it from now on. */
    public void reset() {
        set(defaultValue);
        OutsideSettings source = outside;
        if (source != null) {
            source.reset(id);
        }
        OptionRegistry owner = registry;
        if (owner != null) {
            owner.release(this);
        }
    }

    public boolean isChanged() {
        return !Objects.equals(value, defaultValue);
    }

    public void addListener(ValueListener<T> listener) {
        listeners.add(listener);
    }

    public void removeListener(ValueListener<T> listener) {
        listeners.remove(listener);
    }

    /** Brings a value into the option's range and step; enums and booleans pass through. */
    protected abstract T normalize(T candidate);

    /** Reads a stored value. Throws IllegalArgumentException when it can't be read as this option's type. */
    protected abstract T read(JsonElement element);

    protected abstract JsonElement write(T stored);

    /** Reads a stored value into the option without running listeners; used while loading. */
    final void load(JsonElement element) {
        value = normalize(read(element));
    }

    /** Shows and changes the setting of a part with a file of its own from now on. */
    final void connect(OutsideSettings source) {
        usualDefault = normalize(read(asSaved(source.defaultValue(id))));
        defaultValue = usualDefault;
        built = true;
        value = normalize(read(asSaved(source.value(id))));
        outside = source;
    }

    /** Takes the value the part has now. */
    final void refresh() {
        set(normalize(read(asSaved(outside.value(id)))));
    }

    /** Whether a part with a file of its own keeps the value ({@link OutsideSettings}). */
    public final boolean isOutside() {
        return outside != null;
    }

    private JsonElement asSaved(JsonElement given) {
        if (this instanceof BoolOption && given.isJsonPrimitive() && given.getAsJsonPrimitive().isString()) {
            return switch (given.getAsString()) {
                case "on" -> new JsonPrimitive(true);
                case "off" -> new JsonPrimitive(false);
                default -> given;
            };
        }
        return given;
    }

    /** Whether the option is at this stored value. */
    final boolean holds(JsonElement stored) {
        return value.equals(normalize(read(stored)));
    }

    final JsonElement writeCurrent() {
        return write(value);
    }

    final void attach(OptionRegistry owner) {
        if (registry != null && registry != owner) {
            throw new IllegalStateException(id + " is already registered");
        }
        registry = owner;
        feature.add(this);
    }

    @Override
    public String toString() {
        return id + "=" + value;
    }

    /**
     * Shared builder steps. Every option needs an id, a page and a section; the rest is optional.
     * Labels default to {@code litelights.option.<id>} and {@code litelights.option.<id>.description}.
     */
    @SuppressWarnings("unchecked")
    public abstract static class Builder<T, O extends Option<T>, B extends Builder<T, O, B>> {
        private final String id;
        private final T defaultValue;
        private String page;
        private String section;
        private Cost cost = Cost.FREE;
        private String featureId;
        private String labelKey;
        private String descriptionKey;
        private String creditKey;
        private String tagKey;
        private String lockedTagKey;
        private Condition otherLockWhen;
        private String otherLockedTagKey;
        private BoolOption needs;
        private Condition enabledWhen;
        private BooleanSupplier shownWhen;
        private boolean defaultFollowsInstalledMods;
        private boolean followsDefault;
        private T slowDefault;
        private final Set<RequiredMod> requiredMods = EnumSet.noneOf(RequiredMod.class);
        private Condition forcedWhen;
        private Supplier<T> forcedValue;
        private String forcedTagKey;
        private final Set<RowNote> notes = EnumSet.noneOf(RowNote.class);
        private Supplier<@Nullable Component> detail;
        private boolean isSetOnRelease;
        private String optimizationsSection;
        private String belowId;
        private boolean built = true;

        protected Builder(String id, T defaultValue) {
            this.id = id;
            this.defaultValue = defaultValue;
        }

        /** Page and section in one step: {@code at(Pages.SHADOWS, "quality")}. */
        public B at(String page, String section) {
            this.page = page;
            this.section = section;
            return (B) this;
        }

        public B cost(Cost cost) {
            this.cost = cost;
            return (B) this;
        }

        /** Groups the option with others under one feature state; defaults to the option's own id. */
        public B feature(String featureId) {
            this.featureId = featureId;
            return (B) this;
        }

        /** Uses other translation keys for the label and description, for modules with their own lang files. */
        public B text(String labelKey, String descriptionKey) {
            this.labelKey = labelKey;
            this.descriptionKey = descriptionKey;
            return (B) this;
        }

        /** Gives the row a credit heart, its tooltip read from {@code <label key>.credit}. */
        public B credit() {
            this.creditKey = (labelKey != null ? labelKey : "litelights.option." + id) + ".credit";
            return (B) this;
        }

        public B credit(String translationKey) {
            this.creditKey = translationKey;
            return (B) this;
        }

        /** Shows a small tag on the row, such as {@code litelights.tag.experimental}. */
        public B tag(String translationKey) {
            this.tagKey = translationKey;
            return (B) this;
        }

        /** While the row is greyed out, a small tag saying why, such as {@code litelights.tag.layered_clouds_only}. */
        public B lockedTag(String translationKey) {
            this.lockedTagKey = translationKey;
            return (B) this;
        }

        /** Another reason for being greyed out, which is shown in place of the {@link #lockedTag} while the condition holds. */
        public B lockedTagWhen(Condition condition, String translationKey) {
            this.otherLockWhen = condition;
            this.otherLockedTagKey = translationKey;
            return (B) this;
        }

        public B needs(BoolOption parent) {
            this.needs = parent;
            return (B) this;
        }

        /** Greys the row out while the condition is false, for conditions other than one switch. */
        public B enabledWhen(Condition condition) {
            this.enabledWhen = condition;
            return (B) this;
        }

        public B shownWhen(BooleanSupplier condition) {
            this.shownWhen = condition;
            return (B) this;
        }

        /** The default was worked out from the installed mods; see {@link Option#defaultFollowsInstalledMods()}. */
        public B defaultFollowsInstalledMods() {
            this.defaultFollowsInstalledMods = true;
            return (B) this;
        }

        /** Follows its default into later versions; see {@link Option#followsDefault()}. */
        public B followsDefault() {
            this.followsDefault = true;
            return (B) this;
        }

        /** Another default on slow graphics devices ({@link DeviceTier}). */
        public B slowDefault(T value) {
            this.slowDefault = value;
            return (B) this;
        }

        /** Unavailable, with the reason, while the mod isn't installed. */
        public B needsMod(RequiredMod mod) {
            this.requiredMods.add(mod);
            return (B) this;
        }

        /** While the condition holds the option counts as {@code value}, and its row says why with the tag. */
        public B forcedWhen(Condition condition, T value, String tagKey) {
            return forcedWhen(condition, () -> value, tagKey);
        }

        /** The same for a value that follows something else, asked for each time. */
        public B forcedWhen(Condition condition, Supplier<T> value, String tagKey) {
            this.forcedWhen = condition;
            this.forcedValue = value;
            this.forcedTagKey = tagKey;
            return (B) this;
        }

        public B note(RowNote note) {
            this.notes.add(note);
            return (B) this;
        }

        /** A line under the row (the memory a size takes), asked for each time the row is drawn. */
        public B detail(Supplier<@Nullable Component> line) {
            this.detail = line;
            return (B) this;
        }

        /** Dragging its slider changes nothing until it is let go; see {@link Option#isSetOnRelease()}. */
        public B setOnRelease() {
            this.isSetOnRelease = true;
            return (B) this;
        }

        /** Lists the row in this group of the Optimizations page too. For rows that {@link SettingsLayout} doesn't name. */
        public B alsoOnOptimizations(String section) {
            this.optimizationsSection = section;
            return (B) this;
        }

        /** Puts the row right under another one, wherever that is listed. For rows that {@link SettingsLayout} doesn't name. */
        public B below(String optionId) {
            this.belowId = optionId;
            return (B) this;
        }

        /** For a row whose feature is still to come: unavailable with "not built yet" until {@link Option#markBuilt()}. */
        public B notBuilt() {
            this.built = false;
            return (B) this;
        }

        public abstract O build();

        /** Builds the option and registers it with the shared LiteLights config. */
        public O register() {
            return LiteLightsConfig.registry().register(build());
        }
    }
}
