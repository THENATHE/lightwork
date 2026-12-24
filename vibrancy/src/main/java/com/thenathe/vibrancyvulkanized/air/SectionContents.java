package com.thenathe.vibrancyvulkanized.air;

import java.nio.ByteBuffer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import org.jspecify.annotations.Nullable;

/**
 * What lights have to know about a section to leave out what can't be seen of them. Worked out by the thread that builds the
 * section's mesh, from the same blocks, and in place from the frame on that the mesh is.
 *
 * @param tinted a bit for each block beside a face that colours light, in the order of {@link SectionAir}, or null if any could be
 * @param isSkylit whether light of the sky gets to any face
 */
public record SectionContents(SectionAir air, long @Nullable [] tinted, boolean isSkylit) {
    private static final SectionContents EMPTY = new SectionContents(SectionAir.OPEN, MeshContents.touchedBy(null), false);
    private static final SectionContents UNKNOWN = new SectionContents(SectionAir.OPEN, null, true);

    /** On a meshing thread, right after the mesh was built. */
    public static SectionContents read(RenderSection section, ChunkBuildContext context, ChunkBuildOutput output) {
        LevelSlice blocks = context.cache.getWorldSlice();
        ClosedStates states = ClosedStates.with(context.cache.getBlockModels());
        int originX = section.getOriginX();
        int originY = section.getOriginY();
        int originZ = section.getOriginZ();
        SectionAir air = SectionAir.of((x, y, z) -> states.isClosed(blocks.getBlockState(originX + x, originY + y, originZ + z)));

        BuiltSectionMeshParts translucent = output.getMesh(DefaultTerrainRenderPasses.TRANSLUCENT);
        ByteBuffer tinting = translucent == null ? null : translucent.getVertexData().getDirectBuffer();
        boolean isSkylit = output.meshes.values().stream().anyMatch(mesh -> MeshContents.isSkylit(mesh.getVertexData().getDirectBuffer()));
        return new SectionContents(air, MeshContents.touchedBy(tinting), isSkylit);
    }

    /** For a mesh that came without. Those of sections without any blocks aren't built by a thread. */
    public static SectionContents without(ChunkBuildOutput output) {
        return output.info == BuiltSectionInfo.EMPTY ? EMPTY : UNKNOWN;
    }
}
