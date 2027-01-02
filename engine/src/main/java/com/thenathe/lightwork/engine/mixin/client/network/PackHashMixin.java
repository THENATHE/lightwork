package com.thenathe.lightwork.engine.mixin.client.network;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.api.DataFolder;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.client.PackChecks;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.HttpUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HttpUtil.class)
abstract class PackHashMixin {
    @Unique
    private static final PackChecks LIGHTWORK$CHECKS = new PackChecks(DataFolder.in(FabricLoader.getInstance().getGameDir()).resolve("checked-packs.txt"));
    @Unique
    private static final Counter LIGHTWORK$REMEMBERED = Counter.of("network.pack_hash.remembered");
    @Unique
    private static final Counter LIGHTWORK$READ = Counter.of("network.pack_hash.read");

    @WrapMethod(method = "checkExistingFile")
    private static boolean lightwork$rememberCheck(Path file, HashFunction hashFunction, HashCode expectedHash, Operation<Boolean> original) {
        if (!NetworkRows.PACK_HASH.isActive()) {
            return original.call(file, hashFunction, expectedHash);
        }
        String hash = expectedHash.toString();
        if (LIGHTWORK$CHECKS.isUnchanged(file, hash)) {
            LIGHTWORK$REMEMBERED.add();
            return !CheckMode.isOn()
                    || CheckMode.compare(NetworkRows.PACK_HASH, "a downloaded resource pack", true, () -> original.call(file, hashFunction, expectedHash));
        }
        LIGHTWORK$READ.add();
        boolean isRight = original.call(file, hashFunction, expectedHash);
        if (isRight) {
            LIGHTWORK$CHECKS.noteChecked(file, hash);
        }
        return isRight;
    }

    @Inject(method = "updateModificationTime", at = @At("RETURN"))
    private static void lightwork$noteTime(Path file, CallbackInfo callback) {
        if (NetworkRows.PACK_HASH.isActive()) {
            LIGHTWORK$CHECKS.noteTime(file);
        }
    }
}
