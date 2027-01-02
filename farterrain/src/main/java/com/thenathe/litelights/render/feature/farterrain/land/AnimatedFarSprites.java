package com.thenathe.litelights.render.feature.farterrain.land;

import com.thenathe.litelights.api.LiteLightsMod;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the animated block sprites far land draws moving under Sodium's "Animate Only Visible
 * Textures". With that option on, Sodium animates only the sprites its own visible chunk sections
 * use, and far land reads the block atlas straight from the texture, so far water, lava, magma and
 * the like would hold a still frame whenever no near section shows the same sprite. Each frame far
 * land draws, the animated sprites of the meshes in its draw lists are marked active through
 * Sodium's public sprite API ({@code SpriteUtil.markSpriteActive}), exactly as Sodium marks its own.
 *
 * <p>Only the meshes actually drawn count, so nothing Sodium would rightly leave still is animated.
 * The list is worked out again only when the draw lists are (they are kept while nothing changes)
 * or when the atlas is stitched again, which makes them anew. Without Sodium nothing here runs, and the Sodium class is
 * never loaded: vanilla animates every sprite anyway. Render thread only.
 */
final class AnimatedFarSprites {
    private static final boolean SODIUM = FabricLoader.getInstance().isModLoaded("sodium");

    /** The meshes in this frame's draw lists that show animated sprites, or may. */
    private final List<MeshEntry> drawn = new ArrayList<>();
    /** The animated appearances they show. */
    private final IntOpenHashSet drawnIds = new IntOpenHashSet();
    /** The animated sprites among them, marked each frame far land draws. */
    private final List<TextureAtlasSprite> toMark = new ArrayList<>();
    /** Appearances found not to be animated. */
    private final IntOpenHashSet stillIds = new IntOpenHashSet();
    private boolean listStale = true;
    /** The atlas {@link #stillIds} and the meshes' own animated ids go by. */
    private int atlasGeneration;
    private boolean failed;
    private long marks;

    /** Whether there is anything to do here at all: Sodium is installed and its API answered. */
    static boolean wanted() {
        return SODIUM;
    }

    /** The draw lists are being made again, with this generation of the atlas: forget the meshes in the old ones. */
    void listsCleared(int currentAtlasGeneration) {
        drawn.clear();
        listStale = true;
        if (atlasGeneration != currentAtlasGeneration) {
            atlasGeneration = currentAtlasGeneration;
            stillIds.clear();
        }
    }

    /** A mesh goes into the draw lists. Most show nothing animated, which is found out once. */
    void meshDrawn(MeshEntry mesh) {
        if (mesh.appearanceIds != null && (mesh.animatedIds != null || mesh.animatedIdsOf != atlasGeneration)) {
            drawn.add(mesh);
        }
    }

    /**
     * Marks the drawn animated sprites active for Sodium. Called once a frame far land draws; the
     * list is rebuilt only after the draw lists changed, as they do with the atlas.
     */
    void markDrawn(FarAppearances appearances, TextureAtlas atlas) {
        if (!SODIUM || failed) {
            return;
        }
        try {
            if (listStale) {
                rebuild(appearances, atlas);
                listStale = false;
            }
            for (int i = 0, count = toMark.size(); i < count; i++) {
                SodiumSprites.markActive(toMark.get(i));
            }
            marks += toMark.size();
        } catch (LinkageError | RuntimeException problem) {
            // A Sodium whose sprite API isn't what LiteLights was built against: leave the
            // animation to Sodium for the rest of the session rather than fail far land.
            failed = true;
            LiteLightsMod.LOG.warn("Lightwork: couldn't mark far land's animated textures for Sodium; they may stand still far away", problem);
        }
    }

    private void rebuild(FarAppearances appearances, TextureAtlas atlas) {
        toMark.clear();
        drawnIds.clear();
        for (MeshEntry mesh : drawn) {
            if (mesh.animatedIdsOf != atlasGeneration) {
                mesh.animatedIds = animatedOf(mesh.appearanceIds, appearances, atlas);
                mesh.animatedIdsOf = atlasGeneration;
            }
            if (mesh.animatedIds == null) {
                continue;
            }
            for (int id : mesh.animatedIds) {
                if (drawnIds.add(id)) {
                    TextureAtlasSprite sprite = atlas.getSprite(appearances.appearance(id).sprite());
                    if (!toMark.contains(sprite)) {
                        toMark.add(sprite);
                    }
                }
            }
        }
    }

    /** Those of the appearances whose sprites are animated, or null for none. */
    private int @Nullable [] animatedOf(int[] appearanceIds, FarAppearances appearances, TextureAtlas atlas) {
        IntArrayList animated = new IntArrayList();
        for (int id : appearanceIds) {
            if (stillIds.contains(id)) {
                continue;
            }
            FarAppearances.Appearance appearance = appearances.appearance(id);
            if (appearance != null && SodiumSprites.animated(atlas.getSprite(appearance.sprite()))) {
                animated.add(id);
            } else {
                stillIds.add(id);
            }
        }
        return animated.isEmpty() ? null : animated.toIntArray();
    }

    /** For the QA probe: how many sprites are marked each frame, and how many marks so far. */
    String describe() {
        return SODIUM ? (failed ? "failed" : toMark.size() + " animated of " + drawnIds.size() + " appearances drawn, " + marks + " marks")
            : "no Sodium";
    }

    /** Every distinct appearance id in a mesh's quads (lights carry none), or null for none. */
    static int @Nullable [] appearanceIds(FarMesh mesh) {
        if (!SODIUM || mesh.isEmpty()) {
            return null;
        }
        IntOpenHashSet ids = new IntOpenHashSet();
        int[] quads = mesh.quads();
        int end = mesh.firstQuad()[FarMesh.LIGHTS];
        for (int quad = 0; quad < end; quad++) {
            int appearance = FarQuad.appearance(quads, quad * FarQuad.INTS);
            if (appearance != 0) {
                ids.add(appearance);
            }
        }
        return ids.isEmpty() ? null : ids.toIntArray();
    }

    /** The only class that names Sodium; loaded the first time far land marks a sprite with Sodium installed. */
    private static final class SodiumSprites {
        static void markActive(TextureAtlasSprite sprite) {
            net.caffeinemc.mods.sodium.api.texture.SpriteUtil.INSTANCE.markSpriteActive(sprite);
        }

        static boolean animated(TextureAtlasSprite sprite) {
            return net.caffeinemc.mods.sodium.api.texture.SpriteUtil.INSTANCE.hasAnimation(sprite);
        }
    }
}
