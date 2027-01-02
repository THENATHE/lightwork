package com.thenathe.lightwork.engine.mixin.server.data;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thenathe.lightwork.engine.server.data.PartialData;
import java.util.List;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.commands.data.DataAccessor;
import net.minecraft.server.commands.data.DataCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only where the data is read along a path and forgotten: {@code data get} and the source of {@code data modify}. */
@Mixin(DataCommands.class)
abstract class DataCommandsMixin {
    /** The path comes after the data, so the reading waits for it. */
    @WrapOperation(method = {"getSingleTag", "resolveSourcePath"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/data/DataAccessor;getData()Lnet/minecraft/nbt/CompoundTag;"))
    private static CompoundTag lightwork$waitForPath(DataAccessor accessor, Operation<CompoundTag> original, @Share("accessor") LocalRef<DataAccessor> waiting) {
        if (PartialData.canRead(accessor)) {
            waiting.set(accessor);
            return null;
        }
        return original.call(accessor);
    }

    @WrapOperation(method = {"getSingleTag", "resolveSourcePath"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/arguments/NbtPathArgument$NbtPath;get(Lnet/minecraft/nbt/Tag;)Ljava/util/List;"))
    private static List<Tag> lightwork$readPath(NbtPathArgument.NbtPath path, Tag data, Operation<List<Tag>> original,
                                               @Share("accessor") LocalRef<DataAccessor> waiting) throws CommandSyntaxException {
        DataAccessor accessor = waiting.get();
        if (accessor == null) {
            return original.call(path, data);
        }
        PartialData partial = PartialData.of(accessor, path);
        return partial == null ? original.call(path, accessor.getData()) : partial.get(path);
    }
}
