package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.world.WorldRows;
import com.thenathe.lightwork.engine.world.region.RegionRepair;
import java.nio.file.Path;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RegionFileStorage.class)
abstract class RegionFileStorageMixin {
    @WrapOperation(method = "getRegionFile", at = @At(value = "NEW", target = "net/minecraft/world/level/chunk/storage/RegionFile"))
    private RegionFile lightwork$repairFirst(RegionStorageInfo info, Path file, Path folder, boolean isSynchronous, Operation<RegionFile> original) {
        if (WorldRows.REGION_REPAIR.isActive()) {
            RegionRepair.repair(file);
        }
        return original.call(info, file, folder, isSynchronous);
    }
}
