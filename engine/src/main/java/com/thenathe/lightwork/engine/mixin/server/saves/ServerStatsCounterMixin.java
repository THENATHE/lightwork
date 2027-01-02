package com.thenathe.lightwork.engine.mixin.server.saves;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.stream.JsonWriter;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.thenathe.lightwork.engine.server.ServerRows;
import com.thenathe.lightwork.engine.server.saves.PlayerFiles;
import com.thenathe.lightwork.engine.server.saves.SavedText;
import java.io.BufferedWriter;
import java.nio.charset.Charset;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import net.minecraft.stats.ServerStatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerStatsCounter.class)
abstract class ServerStatsCounterMixin {
    @WrapOperation(method = "save", at = @At(value = "INVOKE", remap = false,
            target = "Ljava/nio/file/Files;newBufferedWriter(Ljava/nio/file/Path;Ljava/nio/charset/Charset;[Ljava/nio/file/OpenOption;)Ljava/io/BufferedWriter;"))
    private BufferedWriter lightwork$saveInBackground(Path file, Charset charset, OpenOption[] options, Operation<BufferedWriter> original,
                                                     @Share("text") LocalRef<SavedText> text) {
        if (!ServerRows.PLAYER_SAVES.isActive()) {
            PlayerFiles.await(file);
            return original.call(file, charset, options);
        }
        text.set(new SavedText(file));
        return text.get();
    }

    @WrapOperation(method = "save", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/google/gson/Gson;toJson(Lcom/google/gson/JsonElement;Lcom/google/gson/stream/JsonWriter;)V"))
    private void lightwork$noteEnd(Gson gson, JsonElement json, JsonWriter writer, Operation<Void> original, @Share("text") LocalRef<SavedText> text) {
        original.call(gson, json, writer);
        if (text.get() != null) {
            text.get().markWhole();
        }
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", remap = false,
            target = "Ljava/nio/file/Files;isRegularFile(Ljava/nio/file/Path;[Ljava/nio/file/LinkOption;)Z"))
    private boolean lightwork$waitForSave(Path file, LinkOption[] options, Operation<Boolean> original) {
        PlayerFiles.await(file);
        return original.call(file, options);
    }
}
