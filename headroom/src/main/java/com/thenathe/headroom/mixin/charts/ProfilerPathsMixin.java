package com.thenathe.headroom.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.charts.ChartRows;
import com.thenathe.headroom.charts.ProfilerPaths;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.util.profiling.ActiveProfiler;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** A section begins as in the game, but with a path that was put together before. */
@Mixin(ActiveProfiler.class)
abstract class ProfilerPathsMixin {
    @Shadow
    @Final
    private List<String> paths;
    @Shadow
    @Final
    private LongList startTimes;
    @Shadow
    private String path;
    @Shadow
    private boolean started;
    @Shadow
    private ActiveProfiler.@Nullable PathEntry currentEntry;

    @Unique
    private final ProfilerPaths headroom$paths = new ProfilerPaths();

    @WrapMethod(method = "push(Ljava/lang/String;)V")
    private void headroom$pushRemembered(String name, Operation<Void> original) {
        if (!started || !ChartRows.LIGHTER_CHARTS.isActive()) {
            original.call(name);
            return;
        }
        path = headroom$paths.of(path, name);
        paths.add(path);
        startTimes.add(Util.getNanos());
        currentEntry = null;
    }
}
