package com.thenathe.lightwork.engine.server.structure;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thenathe.lightwork.engine.mixin.server.structure.CommandSourceStackAccessor;
import com.thenathe.lightwork.engine.server.ServerRows;
import java.util.function.ToIntBiFunction;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jspecify.annotations.Nullable;

/**
 * {@code /locate structure} answers once the search is ready. Only for a command that somebody typed: command blocks,
 * functions, {@code /execute} and remote consoles take the answer from the command itself and get it as always.
 */
public final class LocateLater {
    /** The same as in the command. */
    private static final int SEARCH_RADIUS = 100;

    /** Of the command that is being run, or null. */
    private static @Nullable String typed;

    private LocateLater() {
    }

    /** Returns what {@link #endCommand} needs, as one command can run another. */
    public static @Nullable String beginCommand(String text) {
        String outer = typed;
        typed = text;
        return outer;
    }

    public static void endCommand(@Nullable String outer) {
        typed = outer;
    }

    public static int locate(CommandSourceStack source, ResourceOrTagArgument.Result<Structure> structure,
                             ToIntBiFunction<CommandSourceStack, ResourceOrTagArgument.Result<Structure>> command) {
        if (!canAnswerLater(source)) {
            return command.applyAsInt(source, structure);
        }
        HolderSet<Structure> wanted = structure.unwrap().map(holder -> HolderSet.direct(holder), tag -> tag);
        BlockPos origin = BlockPos.containing(source.getPosition());
        boolean isReady = StructureSearches.prepare(source.getLevel(), wanted, origin, SEARCH_RADIUS, () -> {
            try {
                command.applyAsInt(source, structure);
            } catch (Exception problem) {
                // the command throws this when it finds nothing, without declaring it here
                if (!(problem instanceof CommandSyntaxException nothingFound)) {
                    throw problem;
                }
                source.handleError(nothingFound, false, null);
            }
        });
        if (isReady) {
            return command.applyAsInt(source, structure);
        }
        source.sendSuccess(() -> Component.translatableWithFallback("lightwork.engine.locate.searching", "Searching for %s...", structure.asPrintable()), false);
        return 1;
    }

    private static boolean canAnswerLater(CommandSourceStack source) {
        if (!ServerRows.STRUCTURE_SEARCH.isActive() || typed == null || !isLocateStructure(typed)) {
            return false;
        }
        CommandSourceStackAccessor parts = (CommandSourceStackAccessor) source;
        boolean isTyped = parts.lightwork$source() instanceof MinecraftServer || source.getEntity() instanceof ServerPlayer;
        return isTyped && !parts.lightwork$isSilent() && parts.lightwork$resultCallback() == CommandResultCallback.EMPTY;
    }

    /** Anything that starts another way, such as with {@code execute}, may do something with the answer. */
    static boolean isLocateStructure(String command) {
        String text = command.startsWith("/") ? command.substring(1) : command;
        return text.startsWith("locate structure ") || text.startsWith("minecraft:locate structure ");
    }
}
