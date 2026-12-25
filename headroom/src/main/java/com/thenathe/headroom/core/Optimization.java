package com.thenathe.headroom.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * An optimization with its switch: one row of the Optimizations page. Declare it as a constant, register it in
 * {@link Rows}, and ask {@link #isActive} wherever it does its work.
 *
 * <p>Rows are declared and registered while mixins are being prepared, which is before any class of the game may be loaded.
 * The class that holds the constants must not name one in a field, a method or a static initializer.
 */
public final class Optimization {
    public enum Kind {
        /** Nothing can be seen or felt of it. */
        EXACT,
        /** A small difference to the picture, which the tooltip describes. */
        VISUAL,
        /** Changes how the game plays, and so is always off by default. */
        BEHAVIOUR
    }

    public enum Side {
        CLIENT,
        /** Dedicated servers and the server inside a singleplayer game. */
        SERVER,
        BOTH;

        boolean isOn(boolean client) {
            // a client has a server inside, so it runs everything
            return client || this != CLIENT;
        }
    }

    /** A page of the settings screen and the section on it. */
    public record Place(String page, String section) {
    }

    /** A mod the row can't work without. */
    private record Requirement(String modId, String modName, String lowestVersion) {
        boolean isMet(InstalledMods mods) {
            return mods.isInstalled(modId) && mods.isAtLeast(modId, lowestVersion);
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");

    private final Setting<?> setting;
    private final Function<Object, Switch> wish;
    private final boolean hasAutomatic;
    private final Kind kind;
    private final Side side;
    private final OptimizationGroup group;
    private final List<Place> places;
    private final List<Setting<?>> details;
    private final List<StandDown> standDowns;
    private final @Nullable Requirement requirement;
    private final List<String> commonMixins;
    private final List<String> clientMixins;
    private final boolean isAwaitingNumber;
    private final boolean isFixedAtStart;
    private final boolean isReadyWhileOff;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private List<String> mixins = List.of();
    private List<StandDown> applying = List.of();
    private boolean isRegistered;
    private boolean startedOn;
    private boolean needsPatches;
    private boolean isPatched;
    private @Nullable String failure;
    private @Nullable String missing;
    private boolean isOffByCommand;
    private @Nullable String unavailableReason;
    private @Nullable String limitation;
    private volatile RowStatus status = new RowStatus.Off();
    /** Read in hot code and by every thread, so it is worked out only when something changes. */
    private volatile boolean isActive;

    private Optimization(Builder builder) {
        this.setting = builder.setting;
        this.wish = builder.wish;
        this.hasAutomatic = builder.hasAutomatic;
        this.kind = builder.kind;
        this.side = builder.side;
        this.group = builder.group;
        this.places = List.copyOf(builder.places);
        this.details = List.copyOf(builder.details);
        this.standDowns = List.copyOf(builder.standDowns);
        this.requirement = builder.requirement;
        this.commonMixins = List.copyOf(builder.commonMixins);
        this.clientMixins = List.copyOf(builder.clientMixins);
        this.isAwaitingNumber = builder.isAwaitingNumber;
        this.isFixedAtStart = builder.isFixedAtStart;
        this.isReadyWhileOff = builder.isReadyWhileOff;
    }

    /** A row with On and Off, for what no mod of the usual set overlaps. */
    public static Builder onOff(String id, boolean isOnByDefault) {
        return new Builder(Setting.choice(id, List.of(Switch.ON, Switch.OFF), isOnByDefault ? Switch.ON : Switch.OFF), option -> (Switch) option, false);
    }

    /** A row with Automatic, On and Off, for what an installed mod may do as well. Automatic is the default. */
    public static Builder automatic(String id) {
        return new Builder(Setting.choice(id, Switch.AUTOMATIC), option -> (Switch) option, true);
    }

    /** Like {@link #automatic} for a row that starts Off. */
    public static Builder automaticButOff(String id) {
        return new Builder(Setting.choice(id, Switch.OFF), option -> (Switch) option, true);
    }

    /**
     * A row with options of its own, such as the modes of leaf culling. {@code wish} says for each whether it means on or
     * off, or that an installed mod may do it.
     */
    @SuppressWarnings("unchecked")
    public static <E extends Enum<E>> Builder choice(Setting<E> setting, Function<E, Switch> wish) {
        boolean hasAutomatic = ((Setting.Choice<E>) setting.type()).options().stream().anyMatch(option -> wish.apply(option) == Switch.AUTOMATIC);
        return new Builder(setting, option -> wish.apply((E) option), hasAutomatic);
    }

    /** Called once, by {@link HeadroomCore#register}, with the setting already loaded. */
    synchronized void start(InstalledMods mods, boolean isClient, boolean isOffByCommand) {
        List<String> all = new ArrayList<>(commonMixins);
        if (isClient) {
            all.addAll(clientMixins);
        }
        mixins = List.copyOf(all);
        applying = standDowns.stream().filter(rule -> rule.applies(mods)).toList();
        missing = requirement != null && !requirement.isMet(mods)
                ? "needs " + requirement.modName() + " " + requirement.lowestVersion() + " or newer" : null;
        this.isOffByCommand = isOffByCommand;
        RowStatus atStart = workOut();
        startedOn = atStart instanceof RowStatus.On;
        needsPatches = startedOn || isReadyWhileOff && atStart instanceof RowStatus.Off;
        isRegistered = true;
        refresh();
        setting.onChange(this::refresh);
    }

    /** What the switch and the installed mods come to, before asking if that needs a restart. */
    private RowStatus workOut() {
        if (failure != null) {
            return new RowStatus.Failed(failure);
        }
        if (missing != null) {
            return new RowStatus.Unavailable(missing);
        }
        if (isOffByCommand) {
            return new RowStatus.Unavailable("turned off with " + HeadroomCore.OFF_PROPERTY);
        }
        if (unavailableReason != null) {
            return new RowStatus.Unavailable(unavailableReason);
        }
        Switch wanted = wish.apply(setting.get());
        if (wanted == Switch.OFF) {
            return isAwaitingNumber && !setting.isChosen() ? new RowStatus.AwaitingNumber() : new RowStatus.Off();
        }
        for (StandDown rule : applying) {
            if (rule.isAlways() || wanted == Switch.AUTOMATIC || !hasAutomatic) {
                return rule.clash() != null ? new RowStatus.Unavailable(rule.clash()) : new RowStatus.HandledBy(rule.modName());
            }
        }
        return wanted == Switch.AUTOMATIC && isAwaitingNumber ? new RowStatus.AwaitingNumber() : new RowStatus.On();
    }

    private void refresh() {
        boolean wasActive;
        synchronized (this) {
            wasActive = isActive;
            RowStatus wanted = workOut();
            boolean isWanted = wanted instanceof RowStatus.On;
            boolean canChange = !isFixedAtStart && (needsPatches || mixins.isEmpty());
            if (failure != null || missing != null || isOffByCommand || unavailableReason != null) {
                isActive = false;
                status = wanted;
            } else if (canChange || isWanted == startedOn) {
                isActive = isWanted;
                status = isWanted && limitation != null ? new RowStatus.Partly(limitation) : wanted;
            } else {
                // a row that can change in play may only lack its patches, which a start with it off leaves out
                isActive = startedOn;
                status = new RowStatus.WaitingForRestart(isWanted);
            }
        }
        if (isActive != wasActive) {
            listeners.forEach(Runnable::run);
        }
    }

    public String id() {
        return setting.id();
    }

    /** Every mod the row gives way to, installed or not. */
    public List<StandDown> standDowns() {
        return standDowns;
    }

    /** Whether to do the work now. */
    public boolean isActive() {
        return isActive;
    }

    public RowStatus status() {
        return status;
    }

    public Setting<?> setting() {
        return setting;
    }

    /** Settings that only matter while this is on, to show below its row. */
    public List<Setting<?>> details() {
        return details;
    }

    public Kind kind() {
        return kind;
    }

    public Side side() {
        return side;
    }

    public OptimizationGroup group() {
        return group;
    }

    /** The pages it is on besides the Optimizations page. */
    public List<Place> places() {
        return places;
    }

    public boolean isAwaitingNumber() {
        return isAwaitingNumber;
    }

    public boolean needsRestart() {
        return isFixedAtStart;
    }

    /** The mixins that belong to this row, as class names below {@code com.thenathe.headroom.mixin}. */
    public List<String> mixins() {
        return mixins;
    }

    /** Runs after {@link #isActive} changed, for example to empty a cache. On the thread that changed it. */
    public void onActiveChange(Runnable listener) {
        listeners.add(listener);
    }

    /** Turns it off until the next start. The first reason stays. */
    public void fail(String reason) {
        synchronized (this) {
            if (failure != null) {
                return;
            }
            failure = reason;
        }
        LOGGER.error("{} is off until the game is started again: {}", id(), reason);
        refresh();
    }

    /** For what only shows once the game runs, such as a graphics card without the features. Null when it can run after all. */
    public void setUnavailable(@Nullable String reason) {
        synchronized (this) {
            unavailableReason = reason;
        }
        refresh();
    }

    /** For what it can't do here while the rest of it works. Null when it can do everything. */
    public void setLimitation(@Nullable String reason) {
        synchronized (this) {
            limitation = reason;
        }
        refresh();
    }

    /** Whether its mixins belong into this start of the game. */
    synchronized boolean needsPatches() {
        return needsPatches;
    }

    synchronized void patched() {
        isPatched = true;
    }

    /** Once every mixin config was read. */
    void checkPatches() {
        boolean isMissing;
        synchronized (this) {
            isMissing = isRegistered && needsPatches && !mixins.isEmpty() && !isPatched && failure == null;
        }
        if (isMissing) {
            fail("its patches were not loaded");
        }
    }

    /** Everything but the id and the default is optional. */
    public static final class Builder {
        private final Setting<?> setting;
        private final Function<Object, Switch> wish;
        private final boolean hasAutomatic;
        private Kind kind = Kind.EXACT;
        private Side side = Side.CLIENT;
        private OptimizationGroup group = OptimizationGroup.RENDERING;
        private final List<Place> places = new ArrayList<>();
        private final List<Setting<?>> details = new ArrayList<>();
        private final List<StandDown> standDowns = new ArrayList<>();
        private @Nullable Requirement requirement;
        private final List<String> commonMixins = new ArrayList<>();
        private final List<String> clientMixins = new ArrayList<>();
        private boolean isAwaitingNumber;
        private boolean isFixedAtStart;
        private boolean isReadyWhileOff;

        @SuppressWarnings("unchecked")
        private Builder(Setting<?> setting, Function<?, Switch> wish, boolean hasAutomatic) {
            this.setting = setting;
            this.wish = (Function<Object, Switch>) wish;
            this.hasAutomatic = hasAutomatic;
        }

        public Builder kind(Kind kind) {
            this.kind = kind;
            return this;
        }

        public Builder side(Side side) {
            this.side = side;
            return this;
        }

        /** Its heading on the Optimizations page. */
        public Builder in(OptimizationGroup group) {
            this.group = group;
            return this;
        }

        /** Shows the same row on the page of its field as well. */
        public Builder alsoOn(String page, String section) {
            places.add(new Place(page, section));
            return this;
        }

        public Builder with(Setting<?>... details) {
            Collections.addAll(this.details, details);
            return this;
        }

        /** The mods it gives way to. The first that applies is the one named on the row. */
        public Builder givesWay(StandDown... rules) {
            Collections.addAll(standDowns, rules);
            return this;
        }

        /** A mod it can't work without. Its mixins may name that mod's classes. */
        public Builder needs(String modId, String modName, String lowestVersion) {
            requirement = new Requirement(modId, modName, lowestVersion);
            return this;
        }

        /**
         * The mixins it needs, as class names below {@code com.thenathe.headroom.mixin}. They are applied only if the row is
         * on when the game starts, or {@link #readyWhileOff}, all of them or none, so they have to be in one mixin config with
         * {@link RowMixinPlugin} as its plugin.
         */
        public Builder mixins(String... names) {
            Collections.addAll(commonMixins, names);
            return this;
        }

        /** Mixins that a dedicated server does without, for a row with work on both sides. */
        public Builder clientMixins(String... names) {
            Collections.addAll(clientMixins, names);
            return this;
        }

        /**
         * No gain has been measured yet. Automatic stays off, and a row with On and Off has to be off by default, until the
         * measurement is in and this goes away.
         */
        public Builder awaitingNumber() {
            isAwaitingNumber = true;
            return this;
        }

        /**
         * Applies its mixins although the player has it off, so that it can be turned on without a restart. They have to
         * leave everything as the game does it until then. A row that gives way to another mod still patches nothing.
         */
        public Builder readyWhileOff() {
            isReadyWhileOff = true;
            return this;
        }

        /** A change of the switch only counts from the next start. */
        public Builder needsRestart() {
            isFixedAtStart = true;
            return this;
        }

        public Optimization build() {
            boolean isOnByDefault = wish.apply(setting.defaultValue()) == Switch.ON;
            if (isOnByDefault && isAwaitingNumber) {
                throw new IllegalArgumentException(setting.id() + " waits for a measurement and can't be on by default");
            }
            if (wish.apply(setting.defaultValue()) != Switch.OFF && kind == Kind.BEHAVIOUR) {
                throw new IllegalArgumentException(setting.id() + " changes how the game plays and can't be on by default");
            }
            return new Optimization(this);
        }
    }
}
