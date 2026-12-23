package com.thenathe.headroom.mixin.client.network;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.network.client.PackChecks;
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
    private static final PackChecks HEADROOM$CHECKS = new PackChecks(FabricLoader.getInstance().getGameDir().resolve("headroom").resolve("checked-packs.txt"));
    @Unique
    private static final Counter HEADROOM$REMEMBERED = Counter.of("network.pack_hash.remembered");
    @Unique
    private static final Counter HEADROOM$READ = Counter.of("network.pack_hash.read");

    @WrapMethod(method = "checkExistingFile")
    private static boolean headroom$rememberCheck(Path file, HashFunction hashFunction, HashCode expectedHash, Operation<Boolean> original) {
        if (!NetworkRows.PACK_HASH.isActive()) {
            return original.call(file, hashFunction, expectedHash);
        }
        String hash = expectedHash.toString();
        if (HEADROOM$CHECKS.isUnchanged(file, hash)) {
            HEADROOM$REMEMBERED.add();
            return !CheckMode.isOn()
                    || CheckMode.compare(NetworkRows.PACK_HASH, "a downloaded resource pack", true, () -> original.call(file, hashFunction, expectedHash));
        }
        HEADROOM$READ.add();
        boolean isRight = original.call(file, hashFunction, expectedHash);
        if (isRight) {
            HEADROOM$CHECKS.noteChecked(file, hash);
        }
        return isRight;
    }

    @Inject(method = "updateModificationTime", at = @At("RETURN"))
    private static void headroom$noteTime(Path file, CallbackInfo callback) {
        if (NetworkRows.PACK_HASH.isActive()) {
            HEADROOM$CHECKS.noteTime(file);
        }
    }
}
