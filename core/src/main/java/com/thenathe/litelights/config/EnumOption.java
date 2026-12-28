package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * A choice between the constants of an enum. It is stored as the constant's name in lower case,
 * and each choice's label is {@code <label key>.<name in lower case>}.
 */
public final class EnumOption<E extends Enum<E>> extends Option<E> {
    private final Class<E> type;
    private final List<E> choices;
    private final Map<E, Cost> choiceCosts;
    private final Map<E, String> choiceTags;
    private final Map<E, Feature> choiceFeatures;
    private final Map<E, RequiredMod> choiceMods;
    private final Map<String, E> formerNames;
    private final Set<E> unbuiltChoices = ConcurrentHashMap.newKeySet();
    private final Set<E> unlistedChoices;
    private volatile @Nullable Function<E, Component> labels;

    private EnumOption(Builder<E> builder) {
        super(builder);
        this.type = builder.type;
        this.choices = List.of(builder.type.getEnumConstants());
        this.choiceCosts = Map.copyOf(builder.choiceCosts);
        this.choiceTags = Map.copyOf(builder.choiceTags);
        this.choiceFeatures = Map.copyOf(builder.choiceFeatures);
        this.choiceMods = Map.copyOf(builder.choiceMods);
        this.formerNames = Map.copyOf(builder.formerNames);
        this.unbuiltChoices.addAll(builder.unbuiltChoices);
        this.unlistedChoices = Set.copyOf(builder.unlistedChoices);
        checkDefault();
    }

    public static <E extends Enum<E>> Builder<E> builder(String id, Class<E> type, E defaultValue) {
        return new Builder<>(id, type, defaultValue);
    }

    public List<E> choices() {
        return choices;
    }

    /**
     * The choices a player is shown: all but those that aren't built yet and those another row stands for.
     * One that is set already is listed all the same.
     */
    public List<E> listedChoices() {
        return choices.stream()
                .filter(choice -> choice == get() || !unbuiltChoices.contains(choice) && !unlistedChoices.contains(choice))
                .toList();
    }

    public Class<E> type() {
        return type;
    }

    public String choiceKey(E choice) {
        return labelKey() + "." + storedName(choice);
    }

    /** How a choice reads: from {@link #labels} when the row was given them, else its translation. */
    public Component choiceLabel(E choice) {
        Function<E, Component> given = labels;
        return given != null ? given.apply(choice) : Component.translatable(choiceKey(choice));
    }

    /**
     * Has each choice read as this gives it, asked for whenever the row is drawn (a distance that
     * depends on another row's value). What is stored stays the choice's name.
     */
    public void labels(Function<E, Component> labels) {
        this.labels = labels;
    }

    /** The cost of the row while this choice is picked; the option's own cost unless set per choice. */
    public Cost costOf(E choice) {
        return choiceCosts.getOrDefault(choice, cost());
    }

    /** The cost badge for the current choice. */
    public Cost currentCost() {
        return costOf(get());
    }

    /** A small tag shown next to the choice, such as "Experimental", as a translation key; or null. */
    public String tagKey(E choice) {
        return choiceTags.get(choice);
    }

    /**
     * Whether the choice can be picked. A choice with a feature of its own (TAA in the
     * anti-aliasing option) stays greyed out until that feature is ready, even when the rest of
     * the option works. So does one that isn't built yet or needs a mod that isn't installed.
     */
    public RowState choiceState(E choice) {
        if (unbuiltChoices.contains(choice)) {
            return RowState.NOT_BUILT;
        }
        RequiredMod mod = choiceMods.get(choice);
        if (mod != null && !mod.installed()) {
            return new RowState.Unavailable(mod.reasonKey());
        }
        Feature feature = choiceFeatures.get(choice);
        return feature == null ? RowState.READY : feature.state();
    }

    /** From the owner of a choice that was listed ahead of its feature, once it can be picked. */
    public void markChoiceBuilt(E choice) {
        unbuiltChoices.remove(choice);
    }

    public Feature choiceFeature(E choice) {
        return choiceFeatures.get(choice);
    }

    public static String storedName(Enum<?> choice) {
        return choice.name().toLowerCase(Locale.ROOT);
    }

    @Override
    protected E normalize(E candidate) {
        return candidate;
    }

    @Override
    protected E read(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String name = element.getAsString();
            for (E choice : choices) {
                if (storedName(choice).equals(name)) {
                    return choice;
                }
            }
            E successor = formerNames.get(name);
            if (successor != null) {
                return successor;
            }
        }
        throw new IllegalArgumentException("not one of " + choices + ": " + element);
    }

    @Override
    protected JsonElement write(E stored) {
        return new JsonPrimitive(storedName(stored));
    }

    public static final class Builder<E extends Enum<E>> extends Option.Builder<E, EnumOption<E>, Builder<E>> {
        private final Class<E> type;
        private final Map<E, Cost> choiceCosts;
        private final Map<E, String> choiceTags;
        private final Map<E, Feature> choiceFeatures;
        private final Map<E, RequiredMod> choiceMods;
        private final Map<String, E> formerNames = new HashMap<>();
        private final Set<E> unbuiltChoices;
        private final Set<E> unlistedChoices;

        private Builder(String id, Class<E> type, E defaultValue) {
            super(id, defaultValue);
            this.type = type;
            this.choiceCosts = new EnumMap<>(type);
            this.choiceTags = new EnumMap<>(type);
            this.choiceFeatures = new EnumMap<>(type);
            this.choiceMods = new EnumMap<>(type);
            this.unbuiltChoices = EnumSet.noneOf(type);
            this.unlistedChoices = EnumSet.noneOf(type);
        }

        public Builder<E> choiceCost(E choice, Cost cost) {
            choiceCosts.put(choice, cost);
            return this;
        }

        public Builder<E> choiceTag(E choice, String tagKey) {
            choiceTags.put(choice, tagKey);
            return this;
        }

        /** Gives one choice a feature state of its own (TAA's own failures show on its choice). */
        public Builder<E> choiceFeature(E choice, String featureId) {
            choiceFeatures.put(choice, Feature.of(featureId));
            return this;
        }

        /** The choice can't be picked while the mod isn't installed. */
        public Builder<E> choiceNeedsMod(E choice, RequiredMod mod) {
            choiceMods.put(choice, mod);
            return this;
        }

        /** A choice there once was, by its stored name: files that have it are read as having this one. */
        public Builder<E> formerChoice(String storedName, E successor) {
            formerNames.put(storedName, successor);
            return this;
        }

        /** Knows the choice ahead of its feature, but keeps it out of the list until {@link EnumOption#markChoiceBuilt}. */
        public Builder<E> choiceNotBuilt(E choice) {
            unbuiltChoices.add(choice);
            return this;
        }

        /** A choice that still means what it did to whoever sets it, but that players get to by another row. */
        public Builder<E> choiceUnlisted(E choice) {
            unlistedChoices.add(choice);
            return this;
        }

        @Override
        public EnumOption<E> build() {
            return new EnumOption<>(this);
        }
    }
}
