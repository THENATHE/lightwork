package com.thenathe.lightwork.engine.server.data;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thenathe.lightwork.engine.mixin.server.data.EntitySelectorParserAccessor;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;

/** The {@code nbt=} of a selector. The game reads it, and its condition is asked whenever it takes all of the data. */
public record NbtSelector(EntitySelectorOptions.Modifier option) implements EntitySelectorOptions.Modifier {
    @Override
    public void handle(EntitySelectorParser parser) throws CommandSyntaxException {
        List<Predicate<Entity>> predicates = ((EntitySelectorParserAccessor) parser).lightwork$predicates();
        StringReader reader = parser.getReader();
        int start = reader.getCursor();
        int before = predicates.size();
        option.handle(parser);
        int end = reader.getCursor();
        if (predicates.size() != before + 1) {
            // another mod has its own idea of this option
            return;
        }
        reader.setCursor(start);
        boolean isInverted = parser.shouldInvertValue();
        CompoundTag expected = TagParser.parseCompoundAsArgument(reader);
        reader.setCursor(end);
        Predicate<Entity> original = predicates.getLast();
        predicates.set(before, entity -> {
            PartialData partial = PartialData.of(entity, expected.keySet());
            return partial == null ? original.test(entity) : partial.matches(expected) != isInverted;
        });
    }
}
