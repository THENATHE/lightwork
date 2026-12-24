package net.typho.vibrancy.mixin.storage;

import com.thenathe.litelights.api.VulkanOnly;
import java.util.BitSet;
import net.caffeinemc.mods.sodium.client.gpu.arena.ArenaAggregator;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.ext.RenderRegionExt;
import net.typho.vibrancy.storage.BlockLightStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderRegion.class)
public abstract class RenderRegionMixin implements RenderRegionExt {
    @Unique
    private BlockLightStorage vibrancy$blockLightStorage;
    @Unique
    private int vibrancy$geometryVersion;
    @Unique
    private final BitSet vibrancy$skylitSections = new BitSet(RenderRegion.REGION_SIZE);

    @Inject(
            method = "<init>",
            at = @At("TAIL")
    )
    private void init(int x, int y, int z, ArenaAggregator arenaAggregator, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        vibrancy$blockLightStorage = new BlockLightStorage((RenderRegion) (Object) this);
    }

    @Override
    public BlockLightStorage vibrancy$getBlockLightStorage() {
        return vibrancy$blockLightStorage;
    }

    @Override
    public int vibrancy$getGeometryVersion() {
        return vibrancy$geometryVersion;
    }

    @Override
    public void vibrancy$onGeometryChanged() {
        vibrancy$geometryVersion++;
    }

    @Override
    public boolean vibrancy$isSkylit(int sectionIndex) {
        return vibrancy$skylitSections.get(sectionIndex);
    }

    @Override
    public void vibrancy$setSkylit(int sectionIndex, boolean isSkylit) {
        vibrancy$skylitSections.set(sectionIndex, isSkylit);
    }

    @Inject(
            method = "delete",
            at = @At("TAIL")
    )
    private void delete(CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        vibrancy$blockLightStorage.close();
        vibrancy$geometryVersion++;
    }

    @Inject(
            method = {"onGeometryBufferChange", "onGeometrySegmentChange"},
            at = @At("TAIL")
    )
    private void onGeometryChange(CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        vibrancy$geometryVersion++;
    }

    @Inject(
            method = "addSection",
            at = @At("TAIL")
    )
    private void addSection(
            RenderSection section,
            CallbackInfo ci
    ) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        Vibrancy.onSectionAdded(section);
    }

    @Inject(
            method = "removeSection",
            at = @At("TAIL")
    )
    private void removeSection(
            RenderSection section,
            CallbackInfo ci
    ) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        vibrancy$geometryVersion++;
        vibrancy$blockLightStorage.onSectionRemoved(section);
    }
}
