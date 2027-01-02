package com.thenathe.lightwork.engine.server.data;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.mixin.server.data.BlockDataAccessorAccessor;
import com.thenathe.lightwork.engine.mixin.server.data.EntityDataAccessorAccessor;
import com.thenathe.lightwork.engine.server.ServerRows;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.advancements.predicates.NbtPredicate;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.commands.data.BlockDataAccessor;
import net.minecraft.server.commands.data.DataAccessor;
import net.minecraft.server.commands.data.EntityDataAccessor;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Some fields of an entity or a block entity, for a command that only reads those. This is not a {@link CompoundTag} on
 * purpose, and never gives the one it has away: everything that saves or loads takes such a tag, and one with most of its
 * fields missing would wipe what they were. Commands that change data never come here and always get all of it.
 */
public final class PartialData {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter PARTIAL = Counter.of("server.selective_data.partial");
    private static final Counter FULL = Counter.of("server.selective_data.full");

    /** As in the game's own reading of a path. */
    private static final String END_OF_NAME = " \"'[].{}";

    /** Entities and block entities that couldn't be read this way once, so they are never again. */
    private static final Set<Class<?>> UNREADABLE = ConcurrentHashMap.newKeySet();

    private final CompoundTag fields;

    private PartialData(CompoundTag fields) {
        this.fields = fields;
    }

    /** Whether {@link #of(DataAccessor, NbtPathArgument.NbtPath)} may have something for it. */
    public static boolean canRead(DataAccessor accessor) {
        return ServerRows.SELECTIVE_DATA.isActive() && (accessor.getClass() == EntityDataAccessor.class || accessor.getClass() == BlockDataAccessor.class);
    }

    /** What the path leads to, or null if it takes all of the data to tell. */
    public static @Nullable PartialData of(DataAccessor accessor, NbtPathArgument.NbtPath path) {
        String name = firstName(path);
        if (name == null || !canRead(accessor)) {
            FULL.add();
            return null;
        }
        return accessor instanceof EntityDataAccessor ? of(((EntityDataAccessorAccessor) accessor).lightwork$entity(), Set.of(name))
                : of(((BlockDataAccessorAccessor) accessor).lightwork$entity(), Set.of(name));
    }

    /** The fields with these names, or null if it takes all of the data to tell. */
    public static @Nullable PartialData of(Entity entity, Set<String> names) {
        if (!ServerRows.SELECTIVE_DATA.isActive()) {
            return null;
        }
        return read(entity.getClass(), entity.problemPath(), entity.registryAccess(), names, output -> {
            entity.saveWithoutId(output);
            if (entity instanceof Player player && !player.getInventory().getSelectedItem().isEmpty()) {
                output.store(NbtPredicate.SELECTED_ITEM_TAG, ItemStack.CODEC, player.getInventory().getSelectedItem());
            }
        }, () -> NbtPredicate.getEntityTagToCompare(entity));
    }

    private static @Nullable PartialData of(BlockEntity entity, Set<String> names) {
        HolderGetter.Provider registries = entity.getLevel().registryAccess();
        return read(entity.getClass(), entity.problemPath(), registries, names, entity::saveWithFullMetadata, () -> entity.saveWithFullMetadata(registries));
    }

    private static @Nullable PartialData read(Class<?> type, ProblemReporter.PathElement place, HolderGetter.Provider registries, Set<String> names,
                                              Consumer<ValueOutput> save, Supplier<CompoundTag> saveAll) {
        if (UNREADABLE.contains(type)) {
            FULL.add();
            return null;
        }
        CompoundTag fields;
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(place, LOGGER)) {
            TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
            save.accept(new SelectiveOutput(output, names));
            fields = output.buildResult();
        } catch (RuntimeException problem) {
            // such as a mod that counts on the game's own kind of output. If it is anything else, the full read fails too
            LOGGER.warn("Couldn't read only a part of {}, reading all of it from now on", type.getName(), problem);
            UNREADABLE.add(type);
            FULL.add();
            return null;
        }
        PARTIAL.add();
        if (CheckMode.isOn()) {
            fields = CheckMode.compare(ServerRows.SELECTIVE_DATA, names + " of " + type.getSimpleName(), only(names, fields), () -> only(names, saveAll.get()));
        }
        return new PartialData(fields);
    }

    private static CompoundTag only(Set<String> names, CompoundTag data) {
        CompoundTag wanted = new CompoundTag();
        for (String name : names) {
            Tag value = data.get(name);
            if (value != null) {
                wanted.put(name, value);
            }
        }
        return wanted;
    }

    /** The field a path starts with, or null for one that starts with a condition on the whole. */
    static @Nullable String firstName(NbtPathArgument.NbtPath path) {
        StringReader text = new StringReader(path.asString());
        if (!text.canRead() || text.peek() == '{' || text.peek() == '[') {
            return null;
        }
        if (StringReader.isQuotedStringStart(text.peek())) {
            try {
                return text.readString();
            } catch (CommandSyntaxException impossible) {
                return null;
            }
        }
        while (text.canRead() && END_OF_NAME.indexOf(text.peek()) < 0) {
            text.skip();
        }
        return text.getRead();
    }

    public List<Tag> get(NbtPathArgument.NbtPath path) throws CommandSyntaxException {
        return path.get(fields);
    }

    public int countMatching(NbtPathArgument.NbtPath path) {
        return path.countMatching(fields);
    }

    /** For the names this was read with. */
    public boolean matches(CompoundTag expected) {
        return NbtUtils.compareNbt(expected, fields, true);
    }
}
