package com.thenathe.lightwork.lighting.storage;

import com.thenathe.lightwork.api.SharedBlocks;
import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.air.LampPlaces;
import com.thenathe.lightwork.lighting.air.SectionChange;
import com.thenathe.lightwork.lighting.render.LampBox;
import com.thenathe.lightwork.lighting.render.LampPatches;
import com.thenathe.lightwork.lighting.render.LavaSpots;
import com.thenathe.lightwork.lighting.render.ShadowSpots;
import com.thenathe.lightwork.lighting.resources.ShadowCasters;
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
import org.jspecify.annotations.Nullable;

/** The raytraced lights in a region. Subtle lights are in {@link SubtleLightStorage}, as they reach into neighbouring sections. */
public final class BlockLightStorage implements AutoCloseable {
    public final RenderRegion region;
    public final Map<Place, RaytracedLight> raytracedLights = new LinkedHashMap<>();
    /** What casts the shadows of lights that aren't raytraced, see {@link ShadowCasters}. */
    public final Map<ShadowSpots.Spot, RaytracedLight> shadowLights = new LinkedHashMap<>();
    /** What casts the shadows of lava, see {@link LavaSpots}. */
    public final Map<ShadowSpots.Spot, RaytracedLight> lavaShadows = new LinkedHashMap<>();
    /** What casts the shadows of raytraced lights that share them, see {@link LampPatches}. */
    public final Map<ShadowSpots.Spot, RaytracedLight> sharedShadows = new LinkedHashMap<>();

    public BlockLightStorage(RenderRegion region) {
        this.region = region;
    }

    /** A block, and how far from its normal place the one that shines stands there: several can share a block (Joinery). */
    public record Place(BlockPos block, float x, float y, float z) {
        public Place(BlockPos block) {
            this(block, 0f, 0f, 0f);
        }
    }

    private record LightBlock(BlockPos pos, BlockState state) {
    }

    /** What stands together in one block. */
    private record SharedSpace(BlockPos pos, List<SharedBlocks.Piece> pieces) {
    }

    @Override
    public void close() {
        raytracedLights.values().forEach(RaytracedLight::close);
        raytracedLights.clear();
        shadowLights.values().forEach(RaytracedLight::close);
        shadowLights.clear();
        lavaShadows.values().forEach(RaytracedLight::close);
        lavaShadows.clear();
        sharedShadows.values().forEach(RaytracedLight::close);
        sharedShadows.clear();
        SubtleLightStorage.onRegionRemoved(region);
        HiddenLight.onRegionRemoved(region);
    }

    /** Called for the sections in this region. {@code places} is where the lamps are, or null to look at every block. */
    public void updateLights(RenderSection section, @Nullable LampPlaces places) {
        var old = takeLights(raytracedLights, section);
        var oldShadows = takeLights(shadowLights, section);
        var oldLava = takeLights(lavaShadows, section);
        var oldShared = takeLights(sharedShadows, section);
        var level = Minecraft.getInstance().level;

        if (level == null) {
            return;
        }

        // might've added, removed, or not changed lights, so check them all
        var lights = new ArrayList<LightBlock>();
        var subtleLights = new SubtleLights.Builder();
        var glowing = new ArrayList<ShadowSpots.Glowing>();
        var sharedSpaces = new ArrayList<SharedSpace>();
        var lava = new ArrayList<ShadowSpots.Glowing>();
        var patches = new LampPatches.Found(Map.of(), Set.of());
        var registry = BlockLightType.Raytraced.registry;
        var subtleRegistry = BlockLightType.Subtle.registry;
        var casters = ShadowCasters.casters();
        var chunk = level.getChunk(section.getChunkX(), section.getChunkZ());
        int yIndex = chunk.getSectionIndexFromSectionY(section.getChunkY());

        if (yIndex >= 0 && yIndex < chunk.getSections().length) {
            var chunkSection = chunk.getSection(yIndex);

            boolean maybeShared = SharedBlocks.mayBeIn(section.getPosition().asLong());
            // what stands together in one block isn't among the places
            var lamps = maybeShared ? null : places;
            // the palette can still list blocks that are no longer there
            boolean maybeRaytraced = lamps != null || chunkSection.maybeHas(registry::containsKey);
            boolean maybeSubtle = lamps != null || chunkSection.maybeHas(subtleRegistry::containsKey);
            boolean maybeCasting = lamps != null || chunkSection.maybeHas(casters::containsKey);

            if (nextPlace(lamps, 0) >= 0 && (maybeRaytraced || maybeSubtle || maybeCasting || maybeShared)) {
                // read past the section's own getBlockState, which other mods wrap and which is called for every block here
                var states = chunkSection.getStates();
                // most blocks are the same as the one before them, so what the registries say is kept from one to the next
                BlockState last = null;
                boolean isRaytraced = false;
                BlockLightType.Subtle.Info lastSubtle = null;
                ShadowCasters.Caster caster = null;

                for (int index = nextPlace(lamps, 0); index >= 0; index = nextPlace(lamps, index + 1)) {
                    int x = LampPlaces.x(index);
                    int y = LampPlaces.y(index);
                    int z = LampPlaces.z(index);
                    BlockState state = states.get(x, y, z);

                    if (state != last) {
                        last = state;
                        isRaytraced = maybeRaytraced && registry.containsKey(state);
                        lastSubtle = maybeSubtle ? subtleRegistry.get(state) : null;
                        caster = maybeCasting ? casters.get(state) : null;
                    }

                    if (maybeShared && !state.isAir()) {
                        var pos = new BlockPos(x + section.getOriginX(), y + section.getOriginY(), z + section.getOriginZ());
                        var pieces = SharedBlocks.at(level, pos, state);

                        if (!pieces.isEmpty()) {
                            sharedSpaces.add(new SharedSpace(pos, pieces));
                            continue;
                        }
                    }

                    if (caster != null) {
                        var pos = new BlockPos(x + section.getOriginX(), y + section.getOriginY(), z + section.getOriginZ());

                        if (!caster.isLiquid()) {
                            glowing.add(new ShadowSpots.Glowing(pos, state, caster));
                        } else if (y < 15 ? chunkSection.getBlockState(x, y + 1, z).isAir() : level.getBlockState(pos.above()).isAir()) {
                            lava.add(new ShadowSpots.Glowing(pos, state, caster));
                        }
                    }

                    if (isRaytraced) {
                        lights.add(new LightBlock(new BlockPos(x + section.getOriginX(), y + section.getOriginY(), z + section.getOriginZ()), state));
                    }

                    var subtle = lastSubtle;

                    if (subtle != null) {
                        subtleLights.add(x, y, z, subtle);
                    }
                }

                var surroundings = surroundings(level, section, chunkSection);
                putShadows(shadowLights, ShadowSpots.find(glowing, surroundings), oldShadows, false);
                sharedSpaces.forEach(space -> addShared(space, old, oldShadows, subtleLights));
                putShadows(lavaShadows, LavaSpots.find(lava), oldLava, false);
                patches = LampPatches.find(lampsThatShare(lights), surroundings);
                putShadows(sharedShadows, patches.spots(), oldShared, true);
            }
        }

        for (LightBlock light : lights) {
            var info = registry.get(light.state);

            if (info == null) {
                continue;
            }

            var place = new Place(light.pos);
            RaytracedLight oldLight = old.get(place);

            if (oldLight != null && oldLight.state == light.state && oldLight.info.equals(info) && oldLight.ownBox() == LampBox.WHOLE_BLOCK) {
                old.remove(place);
                raytracedLights.put(place, oldLight);
            } else {
                raytracedLights.put(place, new RaytracedLight(light.pos, light.state, info));
            }

            LampPatches.Sharing sharing = patches.lamps().get(light.pos);
            raytracedLights.get(place).setSharedShadows(sharing == null ? null : new SharedShadows(
                    sharing.closedSides(), sharedShadows.get(sharing.spot()), sharedShadows.get(sharing.upwards()), sharing.axis()));
        }

        old.values().forEach(RaytracedLight::close);
        oldShadows.values().forEach(RaytracedLight::close);
        oldLava.values().forEach(RaytracedLight::close);
        oldShared.values().forEach(RaytracedLight::close);
        SubtleLightStorage.setLights(section.getPosition(), subtleLights.build());
    }

    /** The first place from {@code index} on that has to be looked at, or -1 if there is no other. */
    private static int nextPlace(@Nullable LampPlaces places, int index) {
        if (places != null) {
            return places.next(index);
        }

        return index < LampPlaces.BLOCKS ? index : -1;
    }

    /**
     * The lights of blocks that stand together in one space. Each lamp shines from where it stands. Of those that only glow the
     * brightest has its shadows from there, and the glow itself is that of the whole space, as the game's own light is.
     */
    private void addShared(SharedSpace space, Map<Place, RaytracedLight> old, Map<ShadowSpots.Spot, RaytracedLight> oldShadows, SubtleLights.Builder subtleLights) {
        SharedBlocks.Piece glowing = null;
        SharedBlocks.Piece subtle = null;

        for (SharedBlocks.Piece piece : space.pieces) {
            var info = BlockLightType.Raytraced.registry.get(piece.state());

            if (info != null) {
                var place = new Place(space.pos, piece.x(), piece.y(), piece.z());
                RaytracedLight known = old.get(place);

                if (known != null && known.state == piece.state() && known.info.equals(info) && known.ownBox() != LampBox.WHOLE_BLOCK) {
                    old.remove(place);
                    raytracedLights.put(place, known);
                } else {
                    raytracedLights.put(place, new RaytracedLight(space.pos, piece, info));
                }
            }

            if (ShadowCasters.casters().get(piece.state()) != null && (glowing == null || levelOf(piece) > levelOf(glowing))) {
                glowing = piece;
            }

            if (subtle == null || piece.state().getLightEmission() > subtle.state().getLightEmission()) {
                subtle = BlockLightType.Subtle.registry.get(piece.state()) == null ? subtle : piece;
            }
        }

        if (subtle != null) {
            subtleLights.add(space.pos.getX() & 15, space.pos.getY() & 15, space.pos.getZ() & 15, BlockLightType.Subtle.registry.get(subtle.state()));
        }

        if (glowing != null && levelOf(glowing) >= ShadowSpots.LEAST_LEVEL) {
            var spot = new ShadowSpots.Spot(space.pos, glowing.state(), space.pos.getX() + 0.5 + glowing.x(), space.pos.getY() + 0.5 + glowing.y(),
                    space.pos.getZ() + 0.5 + glowing.z(), levelOf(glowing));
            RaytracedLight known = oldShadows.get(spot);

            // one that had the block for itself until now ends its rays further out
            if (known != null && known.ownBox() != LampBox.WHOLE_BLOCK) {
                oldShadows.remove(spot);
                shadowLights.put(spot, known);
            } else {
                shadowLights.put(spot, new RaytracedLight(spot, glowing));
            }
        }
    }

    private static int levelOf(SharedBlocks.Piece glowing) {
        return ShadowCasters.casters().get(glowing.state()).level();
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
            RaytracedLight known = old.get(spot);

            if (known != null && known.ownBox() == LampBox.WHOLE_BLOCK) {
                old.remove(spot);
                shadows.put(spot, known);
            } else {
                shadows.put(spot, new RaytracedLight(spot, areForLamps));
            }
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
        updateNear(lavaShadows.values(), section, change);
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
        takeLights(lavaShadows, section).values().forEach(RaytracedLight::close);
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
