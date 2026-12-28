package net.typho.vibrancy.storage;

import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import com.thenathe.vibrancyvulkanized.air.SectionChange;
import com.thenathe.vibrancyvulkanized.render.LampPatches;
import com.thenathe.vibrancyvulkanized.render.ShadowSpots;
import com.thenathe.vibrancyvulkanized.resources.ShadowCasters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.typho.vibrancy.BlockLightType;

/** The raytraced lights in a region. Subtle lights are in {@link SubtleLightStorage}, as they reach into neighbouring sections. */
public final class BlockLightStorage implements AutoCloseable {
    public final RenderRegion region;
    public final Map<BlockPos, RaytracedLight> raytracedLights = new LinkedHashMap<>();
    /** What casts the shadows of lights that aren't raytraced, see {@link ShadowCasters}. */
    public final Map<ShadowSpots.Spot, RaytracedLight> shadowLights = new LinkedHashMap<>();
    /** What casts the shadows of raytraced lights that share them, see {@link LampPatches}. */
    public final Map<ShadowSpots.Spot, RaytracedLight> sharedShadows = new LinkedHashMap<>();

    public BlockLightStorage(RenderRegion region) {
        this.region = region;
    }

    private record LightBlock(BlockPos pos, BlockState state) {
    }

    @Override
    public void close() {
        raytracedLights.values().forEach(RaytracedLight::close);
        raytracedLights.clear();
        shadowLights.values().forEach(RaytracedLight::close);
        shadowLights.clear();
        sharedShadows.values().forEach(RaytracedLight::close);
        sharedShadows.clear();
        SubtleLightStorage.onRegionRemoved(region);
        HiddenLight.onRegionRemoved(region);
    }

    /** Called for the sections in this region. */
    public void updateLights(RenderSection section) {
        var old = takeLights(raytracedLights, section);
        var oldShadows = takeLights(shadowLights, section);
        var oldShared = takeLights(sharedShadows, section);
        var level = Minecraft.getInstance().level;

        if (level == null) {
            return;
        }

        // might've added, removed, or not changed lights, so check them all
        var lights = new ArrayList<LightBlock>();
        var subtleLights = new SubtleLights.Builder();
        var glowing = new ArrayList<ShadowSpots.Glowing>();
        var patches = new LampPatches.Found(Map.of(), Set.of());
        var registry = BlockLightType.Raytraced.registry;
        var subtleRegistry = BlockLightType.Subtle.registry;
        var casters = ShadowCasters.casters();
        var chunk = level.getChunk(section.getChunkX(), section.getChunkZ());
        int yIndex = chunk.getSectionIndexFromSectionY(section.getChunkY());

        if (yIndex >= 0 && yIndex < chunk.getSections().length) {
            var chunkSection = chunk.getSection(yIndex);

            // the palette can still list blocks that are no longer there
            boolean maybeRaytraced = chunkSection.maybeHas(registry::containsKey);
            boolean maybeSubtle = chunkSection.maybeHas(subtleRegistry::containsKey);
            boolean maybeCasting = chunkSection.maybeHas(casters::containsKey);

            if (maybeRaytraced || maybeSubtle || maybeCasting) {
                // most blocks are the same as the one before them, so what the registries say is kept from one to the next
                BlockState last = null;
                boolean isRaytraced = false;
                BlockLightType.Subtle.Info lastSubtle = null;
                ShadowCasters.Caster caster = null;

                for (int x = 0; x < 16; x++) {
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            BlockState state = chunkSection.getBlockState(x, y, z);

                            if (state != last) {
                                last = state;
                                isRaytraced = maybeRaytraced && registry.containsKey(state);
                                lastSubtle = maybeSubtle ? subtleRegistry.get(state) : null;
                                caster = maybeCasting ? casters.get(state) : null;
                            }

                            if (caster != null) {
                                glowing.add(new ShadowSpots.Glowing(new BlockPos(x + section.getOriginX(), y + section.getOriginY(), z + section.getOriginZ()), state, caster));
                            }

                            if (isRaytraced) {
                                lights.add(new LightBlock(new BlockPos(x + section.getOriginX(), y + section.getOriginY(), z + section.getOriginZ()), state));
                            }

                            var subtle = lastSubtle;

                            if (subtle != null) {
                                subtleLights.add(x, y, z, subtle);
                            }
                        }
                    }
                }

                var surroundings = surroundings(level, section, chunkSection);
                putShadows(shadowLights, ShadowSpots.find(glowing, surroundings), oldShadows, false);
                patches = LampPatches.find(lampsThatShare(lights), surroundings);
                putShadows(sharedShadows, patches.spots(), oldShared, true);
            }
        }

        for (LightBlock light : lights) {
            var info = registry.get(light.state);

            if (info == null) {
                continue;
            }

            RaytracedLight oldLight = old.get(light.pos);

            if (oldLight != null && oldLight.state == light.state && oldLight.info.equals(info)) {
                old.remove(light.pos);
                raytracedLights.put(light.pos, oldLight);
            } else {
                raytracedLights.put(light.pos, new RaytracedLight(light.pos, light.state, info));
            }

            LampPatches.Sharing sharing = patches.lamps().get(light.pos);
            raytracedLights.get(light.pos).setSharedShadows(sharing == null ? null : new SharedShadows(
                    sharing.closedSides(), sharedShadows.get(sharing.spot()), sharedShadows.get(sharing.upwards()), sharing.axis()));
        }

        old.values().forEach(RaytracedLight::close);
        oldShadows.values().forEach(RaytracedLight::close);
        oldShared.values().forEach(RaytracedLight::close);
        SubtleLightStorage.setLights(section.getPosition(), subtleLights.build());
    }

    /** As {@link LampPatches#find} takes them, with how far they shine in place of a level. */
    private static List<ShadowSpots.Glowing> lampsThatShare(List<LightBlock> lights) {
        var lamps = new ArrayList<ShadowSpots.Glowing>();

        for (LightBlock light : lights) {
            var info = BlockLightType.Raytraced.registry.get(light.state);

            if (info != null && !ShadowCasters.isWithoutShadows(light.state)
                    && LampPatches.canShare(light.state, info.offset().x(), info.offset().y(), info.offset().z(), info.radius())) {
                lamps.add(new ShadowSpots.Glowing(light.pos, light.state, new ShadowCasters.Caster(Mth.ceil(info.radius()), true)));
            }
        }

        return lamps;
    }

    private static void putShadows(Map<ShadowSpots.Spot, RaytracedLight> shadows, Collection<ShadowSpots.Spot> spots,
                                   Map<ShadowSpots.Spot, RaytracedLight> old, boolean areForLamps) {
        for (ShadowSpots.Spot spot : spots) {
            RaytracedLight known = old.remove(spot);
            shadows.put(spot, known == null ? new RaytracedLight(spot, areForLamps) : known);
        }
    }

    /** Blocks beside the section can be in the way of a light at its edge. */
    private static ShadowSpots.Surroundings surroundings(ClientLevel level, RenderSection section, LevelChunkSection blocks) {
        var casters = ShadowCasters.casters();
        var pos = new BlockPos.MutableBlockPos();

        return (x, y, z) -> {
            boolean isInSection = x >> 4 == section.getChunkX() && y >> 4 == section.getChunkY() && z >> 4 == section.getChunkZ();
            BlockState state = isInSection ? blocks.getBlockState(x & 15, y & 15, z & 15) : level.getBlockState(pos.set(x, y, z));

            if (state.isSolidRender()) {
                return true;
            }

            var caster = casters.get(state);
            return caster != null && caster.isFullBlock();
        };
    }

    /** Called for sections in this region and next to it. */
    public void updateNear(RenderSection section, SectionChange change) {
        updateNear(raytracedLights.values(), section, change);
        updateNear(shadowLights.values(), section, change);
        updateNear(sharedShadows.values(), section, change);
    }

    private static void updateNear(Collection<RaytracedLight> lights, RenderSection section, SectionChange change) {
        for (RaytracedLight light : lights) {
            if (light.reaches(section)) {
                light.onSectionChanged(section, change);
            }
        }
    }

    public void onSectionRemoved(RenderSection section) {
        takeLights(raytracedLights, section).values().forEach(RaytracedLight::close);
        takeLights(shadowLights, section).values().forEach(RaytracedLight::close);
        takeLights(sharedShadows, section).values().forEach(RaytracedLight::close);
        HiddenLight.onSectionRemoved(section.getPosition());
        SubtleLightStorage.onSectionRemoved(section.getPosition());
    }

    private static <K> Map<K, RaytracedLight> takeLights(Map<K, RaytracedLight> lights, RenderSection section) {
        var taken = new LinkedHashMap<K, RaytracedLight>();

        lights.entrySet().removeIf(entry -> {
            RaytracedLight light = entry.getValue();
            boolean isInSection = light.pos.getX() >> 4 == section.getChunkX()
                    && light.pos.getY() >> 4 == section.getChunkY()
                    && light.pos.getZ() >> 4 == section.getChunkZ();

            if (isInSection) {
                taken.put(entry.getKey(), light);
            }

            return isInSection;
        });

        return taken;
    }
}
