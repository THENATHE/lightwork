package com.thenathe.lightwork.engine.mixin.server.saves;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.server.saves.PlayerDataSaves;
import com.thenathe.lightwork.engine.server.saves.PlayerFiles;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerDataStorage.class)
abstract class PlayerDataStorageMixin {
    @Shadow
    @Final
    private File playerDir;

    @WrapOperation(method = "save", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/NbtIo;writeCompressed(Lnet/minecraft/nbt/CompoundTag;Ljava/nio/file/Path;)V"))
    private void lightwork$keepData(CompoundTag data, Path temporary, Operation<Void> original) {
        if (!PlayerDataSaves.keep(data, temporary)) {
            original.call(data, temporary);
        }
    }

    @WrapOperation(method = "save", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Util;safeReplaceFile(Ljava/nio/file/Path;Ljava/nio/file/Path;Ljava/nio/file/Path;)V"))
    private void lightwork$saveInBackground(Path file, Path temporary, Path backup, Operation<Void> original) throws IOException {
        if (!PlayerDataSaves.replace(file, temporary, backup)) {
            original.call(file, temporary, backup);
        }
    }

    @Inject(method = "load(Lnet/minecraft/server/players/NameAndId;)Ljava/util/Optional;", at = @At("HEAD"))
    private void lightwork$waitForSave(NameAndId player, CallbackInfoReturnable<Optional<CompoundTag>> info) {
        PlayerFiles.await(playerDir.toPath().resolve(player.id() + ".dat"));
    }
}
