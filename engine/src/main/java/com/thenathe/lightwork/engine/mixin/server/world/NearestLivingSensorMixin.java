package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import com.thenathe.lightwork.engine.world.entity.NearestFirst;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.sensing.NearestLivingEntitySensor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NearestLivingEntitySensor.class)
abstract class NearestLivingSensorMixin {
    @Unique
    private static final Counter LIGHTWORK$SORTED = Counter.of("world.nearest_sort.sorted");

    @WrapOperation(method = "doTick", at = @At(value = "INVOKE", target = "Ljava/util/List;sort(Ljava/util/Comparator;)V"))
    private void lightwork$measureOnce(List<LivingEntity> mobs, Comparator<LivingEntity> nearestFirst, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity body) {
        if (!WorldRows.NEAREST_SORT.isActive()) {
            original.call(mobs, nearestFirst);
            return;
        }
        LIGHTWORK$SORTED.add();
        List<LivingEntity> before = CheckMode.isOn() ? new ArrayList<>(mobs) : List.of();
        NearestFirst.sort(mobs, body::distanceToSqr);
        if (CheckMode.isOn()) {
            original.call(before, nearestFirst);
            if (CheckMode.compare(WorldRows.NEAREST_SORT, "the order of the mobs around one", mobs, () -> before) == before) {
                for (int i = 0; i < before.size(); i++) {
                    mobs.set(i, before.get(i));
                }
            }
        }
    }
}
