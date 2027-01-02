package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.world.WorldRows;
import com.thenathe.lightwork.engine.world.region.RegionDeflaterStream;
import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.util.zip.Deflater;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RegionFileVersion.class)
abstract class RegionFileVersionMixin {
    @WrapMethod(method = "wrap(Ljava/io/OutputStream;)Ljava/io/OutputStream;")
    private OutputStream lightwork$keepDeflater(OutputStream output, Operation<OutputStream> original) {
        if ((Object) this != RegionFileVersion.VERSION_DEFLATE || !WorldRows.REGION_DEFLATE.isActive()) {
            return original.call(output);
        }
        int level = WorldRows.packsRegionsFast() ? RegionDeflaterStream.FAST_LEVEL : Deflater.DEFAULT_COMPRESSION;
        return new BufferedOutputStream(new RegionDeflaterStream(output, level));
    }
}
