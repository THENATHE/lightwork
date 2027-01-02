package com.thenathe.lightwork.lighting.mixin.storage;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.air.RegionContents;
import com.thenathe.lightwork.lighting.ext.RenderRegionExt;
import com.thenathe.lightwork.lighting.storage.BlockLightStorage;
import net.caffeinemc.mods.sodium.client.gpu.arena.ArenaAggregator;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderRegion.class)
public abstract class RenderRegionMixin implements RenderRegionExt {
    @Unique
    private BlockLightStorage lightwork$blockLightStorage;
    @Unique
    private int lightwork$geometryVersion;
    @Unique
    private final RegionContents lightwork$contents = new RegionContents(RenderRegion.REGION_SIZE);

    @Inject(
            method = "<init>",
            at = @At("TAIL")
    )
    private void init(int x, int y, int z, ArenaAggregator arenaAggregator, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        lightwork$blockLightStorage = new BlockLightStorage((RenderRegion) (Object) this);
    }

    @Override
    public BlockLightStorage lightwork$getBlockLightStorage() {
        return lightwork$blockLightStorage;
    }

    @Override
    public int lightwork$getGeometryVersion() {
        return lightwork$geometryVersion;
    }

    @Override
    public void lightwork$onGeometryChanged() {
        lightwork$geometryVersion++;
    }

    @Override
    public RegionContents lightwork$getContents() {
        return lightwork$contents;
    }

    @Inject(
            method = "delete",
            at = @At("TAIL")
    )
    private void delete(CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        lightwork$blockLightStorage.close();
        lightwork$contents.clear();
        lightwork$geometryVersion++;
    }

    @Inject(
            method = {"onGeometryBufferChange", "onGeometrySegmentChange"},
            at = @At("TAIL")
    )
    private void onGeometryChange(CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        lightwork$geometryVersion++;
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

        WorkNames.run("Lightwork lights of new sections", () -> Lighting.onSectionAdded(section));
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

        lightwork$geometryVersion++;
        lightwork$contents.remove(section.getSectionIndex());
        WorkNames.run("Lightwork lights of new sections", () -> lightwork$blockLightStorage.onSectionRemoved(section));
    }
}
