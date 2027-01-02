package com.thenathe.vibrancyvulkanized.air;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import org.jspecify.annotations.Nullable;

/**
 * What lights have to know about a section to leave out what can't be seen of them. Worked out by the thread that builds the
 * section's mesh, from the same blocks, and in place from the frame on that the mesh is.
 *
 * @param tinted a bit for each block beside a face that colours light, in the order of {@link SectionAir}, or null if any could be
 * @param isSkylit whether light of the sky gets to any face
 * @param solid what the shadows of all that isn't translucent depend on, or null if that isn't known
 * @param translucent the same for the rest
 * @param lamps where light comes from, or null if that isn't known
 */
public record SectionContents(SectionAir air, long @Nullable [] tinted, boolean isSkylit, @Nullable MeshPrint solid, @Nullable MeshPrint translucent,
                              @Nullable LampPlaces lamps) {
    static final SectionContents EMPTY = new SectionContents(SectionAir.OPEN, MeshContents.touchedBy(null), false, MeshPrint.EMPTY, MeshPrint.EMPTY, LampPlaces.NONE);
    static final SectionContents UNKNOWN = new SectionContents(SectionAir.OPEN, null, true, null, null, null);

    /** On a meshing thread, right after the mesh was built. */
    public static SectionContents read(RenderSection section, ChunkBuildContext context, ChunkBuildOutput output) {
        LevelSlice blocks = context.cache.getWorldSlice();
        ClosedStates states = ClosedStates.with(context.cache.getBlockModels());
        int originX = section.getOriginX();
        int originY = section.getOriginY();
        int originZ = section.getOriginZ();
        LampPlaces.Finder lamps = new LampPlaces.Finder((x, y, z) -> blocks.getBlockState(originX + x, originY + y, originZ + z));
        SectionAir air = SectionAir.of(states.of(lamps));

        BuiltSectionMeshParts translucent = output.getMesh(DefaultTerrainRenderPasses.TRANSLUCENT);
        ByteBuffer tinting = translucent == null ? null : translucent.getVertexData().getDirectBuffer();
        boolean isSkylit = output.meshes.values().stream().anyMatch(mesh -> MeshContents.isSkylit(mesh.getVertexData().getDirectBuffer()));
        MeshPrint solid = print(output, false, DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT);
        MeshPrint seeThrough = print(output, true, DefaultTerrainRenderPasses.TRANSLUCENT);
        return new SectionContents(air, MeshContents.touchedBy(tinting), isSkylit, solid, seeThrough, lamps.found());
    }

    private static MeshPrint print(ChunkBuildOutput output, boolean hasColor, TerrainRenderPass... passes) {
        List<ByteBuffer> meshes = new ArrayList<>();

        for (TerrainRenderPass pass : passes) {
            BuiltSectionMeshParts mesh = output.getMesh(pass);

            if (mesh != null) {
                meshes.add(mesh.getVertexData().getDirectBuffer());
            }
        }

        return MeshPrint.of(meshes, hasColor);
    }

    /** For a mesh that came without. Those of sections without any blocks aren't built by a thread. */
    public static SectionContents without(ChunkBuildOutput output) {
        return output.info == BuiltSectionInfo.EMPTY ? EMPTY : UNKNOWN;
    }

    boolean castsShadows() {
        return solid == null || translucent == null || !solid.isEmpty() || !translucent.isEmpty();
    }

    SectionChange changeTo(SectionContents next) {
        if (solid == null || translucent == null || next.solid == null || next.translucent == null) {
            return SectionChange.EVERYTHING;
        }

        return new SectionChange(solid.differencesTo(next.solid), translucent.differencesTo(next.translucent), !air.equals(next.air), false);
    }
}
