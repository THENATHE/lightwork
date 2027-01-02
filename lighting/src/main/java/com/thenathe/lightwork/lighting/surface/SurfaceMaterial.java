package com.thenathe.lightwork.lighting.surface;

import com.thenathe.lightwork.lighting.SurfaceKind;
import com.thenathe.lightwork.lighting.surface.SurfaceHeights.Shape;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

/**
 * What a block's surface is like.
 *
 * @param roughness from 0, a mirror, to 1
 * @param relief how much of the texture's light and dark is taken for bumps and hollows: 0 for a flat surface, below 0 if
 *         the dark parts are the ones that stick out
 * @param shape what the texture's heights are worked out from
 * @param kind what it is made of
 * @param strength how much of the relief of its kind the player wants, 1 for all of it
 */
record SurfaceMaterial(float roughness, float relief, Shape shape, SurfaceKind kind, float strength) {
    static final SurfaceMaterial FALLBACK = new SurfaceMaterial(0.75F, 0.8F, SurfaceKind.OTHER);

    /** By the sounds a block makes, which say what it is made of. Mods and data packs use the same ones. */
    private static final Map<String, SurfaceMaterial> BY_SOUND = Map.ofEntries(
            entry("stone", 0.75F, 1.0F, SurfaceKind.STONE),
            entry("deepslate", 0.75F, 1.0F, SurfaceKind.STONE),
            entry("deepslate_bricks", 0.5F, 1.0F, SurfaceKind.BRICK),
            entry("deepslate_tiles", 0.45F, 1.0F, SurfaceKind.BRICK),
            entry("polished_deepslate", 0.35F, 0.8F, SurfaceKind.STONE),
            entry("tuff", 0.8F, 1.0F, SurfaceKind.STONE),
            entry("tuff_bricks", 0.55F, 1.0F, SurfaceKind.BRICK),
            entry("polished_tuff", 0.4F, 0.8F, SurfaceKind.STONE),
            entry("basalt", 0.6F, 1.0F, SurfaceKind.STONE),
            entry("nether_bricks", 0.5F, 1.0F, SurfaceKind.BRICK),
            entry("netherrack", 0.9F, 1.0F, SurfaceKind.STONE),
            entry("mud_bricks", 0.8F, 1.0F, SurfaceKind.BRICK),
            entry("packed_mud", 0.8F, 1.0F, SurfaceKind.SOFT),
            entry("bone_block", 0.55F, 0.8F, SurfaceKind.STONE),
            entry("decorated_pot", 0.5F, 0.6F, SurfaceKind.OTHER),

            entry("metal", 0.25F, 0.4F, SurfaceKind.METAL),
            entry("iron", 0.25F, 0.4F, SurfaceKind.METAL),
            entry("copper", 0.3F, 0.6F, SurfaceKind.METAL),
            entry("copper_bulb", 0.3F, 0.6F, SurfaceKind.METAL),
            entry("copper_grate", 0.35F, 0.4F, SurfaceKind.METAL),
            entry("netherite_block", 0.35F, 0.6F, SurfaceKind.METAL),
            entry("anvil", 0.4F, 0.4F, SurfaceKind.METAL),
            entry("chain", 0.35F, 0.0F, SurfaceKind.METAL),
            entry("lantern", 0.35F, 0.0F, SurfaceKind.METAL),
            entry("lodestone", 0.5F, 0.8F, SurfaceKind.STONE),
            entry("heavy_core", 0.45F, 0.6F, SurfaceKind.METAL),

            entry("glass", 0.08F, 0.0F, SurfaceKind.OTHER),
            entry("ice", 0.12F, 0.2F, SurfaceKind.OTHER),
            entry("blue_ice", 0.1F, 0.2F, SurfaceKind.OTHER),
            entry("brittle_ice", 0.12F, 0.2F, SurfaceKind.OTHER),
            entry("frosted_ice", 0.2F, 0.2F, SurfaceKind.OTHER),
            entry("packed_ice", 0.15F, 0.2F, SurfaceKind.OTHER),
            entry("amethyst_block", 0.25F, 0.6F, SurfaceKind.OTHER),
            entry("slime_block", 0.12F, 0.0F, SurfaceKind.OTHER),
            entry("honey_block", 0.1F, 0.0F, SurfaceKind.OTHER),
            entry("resin", 0.25F, 0.6F, SurfaceKind.OTHER),
            entry("resin_bricks", 0.35F, 1.0F, SurfaceKind.BRICK),
            entry("froglight", 0.35F, 0.2F, SurfaceKind.OTHER),
            // wet
            entry("mud", 0.35F, 0.6F, SurfaceKind.SOFT),

            entry("wood", 0.55F, 1.0F, SurfaceKind.WOOD),
            entry("bamboo_wood", 0.5F, 1.0F, SurfaceKind.WOOD),
            entry("nether_wood", 0.55F, 1.0F, SurfaceKind.WOOD),
            entry("cherry_wood", 0.55F, 1.0F, SurfaceKind.WOOD),
            entry("chiseled_bookshelf", 0.65F, 0.6F, SurfaceKind.WOOD),

            entry("gravel", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("sand", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("suspicious_sand", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("suspicious_gravel", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("soul_sand", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("soul_soil", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("rooted_dirt", 0.95F, 0.8F, SurfaceKind.SOFT),
            entry("snow", 0.85F, 0.6F, SurfaceKind.SOFT),
            entry("powder_snow", 1.0F, 0.6F, SurfaceKind.SOFT),
            entry("wool", 1.0F, 0.6F, SurfaceKind.SOFT),
            entry("moss", 1.0F, 0.6F, SurfaceKind.PLANT),
            entry("moss_carpet", 1.0F, 0.6F, SurfaceKind.PLANT),
            entry("sponge", 1.0F, 0.8F, SurfaceKind.SOFT),

            // the ground as well as plants, whose crossed planes have no bumps
            entry("grass", 1.0F, 0.5F, SurfaceKind.PLANT),
            entry("crop", 1.0F, 0.0F, SurfaceKind.PLANT),
            entry("vine", 1.0F, 0.0F, SurfaceKind.PLANT),
            entry("ladder", 0.7F, 0.0F, SurfaceKind.WOOD),
            entry("cherry_leaves", 0.85F, 0.3F, SurfaceKind.PLANT),
            entry("azalea_leaves", 0.85F, 0.3F, SurfaceKind.PLANT),
            entry("poplar_leaves", 0.85F, 0.3F, SurfaceKind.PLANT)
    );

    private static Map.Entry<String, SurfaceMaterial> entry(String sound, float roughness, float relief, SurfaceKind kind) {
        return Map.entry(sound, new SurfaceMaterial(roughness, relief, kind));
    }

    /** Textures that are painted, or a picture of something soft, whatever lines there are in them. */
    private static final Set<String> FLAT = Set.of(
            "wool", "bookshelf", "grass", "podzol", "mycelium", "nylium", "path", "farmland", "leaves", "glazed", "powder", "carpet", "bed"
    );

    /** What is laid in courses, by which it is told apart from the rock that it sounds like. */
    private static final Set<String> LAID = Set.of("brick", "bricks", "tile", "tiles", "shingles", "paving", "pavers");

    SurfaceMaterial(float roughness, float relief, SurfaceKind kind) {
        this(roughness, relief, Shape.AUTO, kind, 1.0F);
    }

    /** What is known about a block beside its name, all of which mods set for their blocks as well. */
    interface Clues {
        Clues NONE = tag -> false;

        boolean is(TagKey<Block> tag);

        /** Whether it is an ore by how the game has it drop experience. */
        default boolean isOre() {
            return false;
        }

        /** What it is made of, by the instrument that a note block on it plays, or else by its colour on maps. Null if neither says. */
        default @Nullable SurfaceKind kind() {
            return null;
        }
    }

    private static Shape shapeOf(List<String> words, boolean isOre) {
        if (isOre || words.contains("gilded")) {
            return Shape.SPOTS;
        }

        return words.stream().anyMatch(FLAT::contains) ? Shape.FLAT : Shape.AUTO;
    }

    static SurfaceMaterial of(Block block) {
        BlockState state = block.defaultBlockState();
        String sound = state.getSounds().map(sounds -> sounds.identifier().getPath()).orElse(null);
        return of(BuiltInRegistries.BLOCK.getKey(block).getPath(), sound, cluesOf(state));
    }

    private static Clues cluesOf(BlockState state) {
        return new Clues() {
            @Override
            public boolean is(TagKey<Block> tag) {
                try {
                    return state.is(tag);
                } catch (IllegalStateException noTags) {
                    return false; // they come with a world
                }
            }

            @Override
            public boolean isOre() {
                return state.getBlock() instanceof DropExperienceBlock || state.getBlock() instanceof RedStoneOreBlock;
            }

            @Override
            public @Nullable SurfaceKind kind() {
                return switch (state.instrument()) {
                    case BASS -> SurfaceKind.WOOD;
                    case BASEDRUM -> SurfaceKind.STONE;
                    case SNARE, FLUTE, GUITAR -> SurfaceKind.SOFT;
                    case BELL, IRON_XYLOPHONE, TRUMPET, TRUMPET_EXPOSED, TRUMPET_WEATHERED, TRUMPET_OXIDIZED -> SurfaceKind.METAL;
                    case HAT, CHIME, XYLOPHONE, PLING -> SurfaceKind.OTHER;
                    default -> kindOf(state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
                };
            }
        };
    }

    private static @Nullable SurfaceKind kindOf(MapColor color) {
        if (color == MapColor.WOOD) {
            return SurfaceKind.WOOD;
        }

        if (color == MapColor.STONE || color == MapColor.DEEPSLATE || color == MapColor.NETHER) {
            return SurfaceKind.STONE;
        }

        if (color == MapColor.METAL || color == MapColor.GOLD || color == MapColor.RAW_IRON) {
            return SurfaceKind.METAL;
        }

        if (color == MapColor.SAND || color == MapColor.DIRT || color == MapColor.WOOL || color == MapColor.SNOW || color == MapColor.CLAY) {
            return SurfaceKind.SOFT;
        }

        return color == MapColor.PLANT || color == MapColor.GRASS ? SurfaceKind.PLANT : null;
    }

    /** By the block's name and the name of its sounds alone, null if it has none. */
    static SurfaceMaterial of(String block, @Nullable String sound) {
        return of(block, sound, Clues.NONE);
    }

    static SurfaceMaterial of(String block, @Nullable String sound, Clues clues) {
        List<String> words = Arrays.asList(block.split("_"));
        boolean isOre = words.contains("ore") || clues.isOre();
        SurfaceMaterial known = sound == null ? null : BY_SOUND.get(sound);
        SurfaceMaterial material = of(words, known == null ? usual(clues) : known);
        SurfaceKind kind = material.kind;

        if (isOre || clues.is(BlockTags.ORES)) {
            kind = SurfaceKind.ORE;
        } else if (clues.is(BlockTags.PLANKS) || clues.is(BlockTags.LOGS)) {
            kind = SurfaceKind.WOOD;
        } else if (kind == SurfaceKind.STONE && (words.stream().anyMatch(LAID::contains) || clues.is(BlockTags.STONE_BRICKS))) {
            // cut to size, and not as rough as where it was broken
            return new SurfaceMaterial(Math.min(material.roughness, 0.65F), material.relief, shapeOf(words, isOre), SurfaceKind.BRICK, 1.0F);
        }

        return new SurfaceMaterial(material.roughness, material.relief, shapeOf(words, isOre), kind, 1.0F);
    }

    /** For blocks with sounds of their own, as many mods have: what most of the same kind are like. */
    private static SurfaceMaterial usual(Clues clues) {
        SurfaceKind kind;

        if (clues.is(BlockTags.LEAVES)) {
            kind = SurfaceKind.PLANT;
        } else if (clues.is(BlockTags.WOOL) || clues.is(BlockTags.SAND) || clues.is(BlockTags.DIRT)) {
            kind = SurfaceKind.SOFT;
        } else if (clues.is(BlockTags.TERRACOTTA)) {
            kind = SurfaceKind.STONE;
        } else if (clues.kind() != null) {
            kind = clues.kind();
        } else if (clues.is(BlockTags.MINEABLE_WITH_AXE)) {
            kind = SurfaceKind.WOOD;
        } else if (clues.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            kind = SurfaceKind.STONE;
        } else if (clues.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            kind = SurfaceKind.SOFT;
        } else if (clues.is(BlockTags.MINEABLE_WITH_HOE)) {
            kind = SurfaceKind.PLANT;
        } else {
            return FALLBACK;
        }

        return switch (kind) {
            case WOOD -> BY_SOUND.get("wood");
            case STONE -> BY_SOUND.get("stone");
            case METAL -> BY_SOUND.get("metal");
            case SOFT -> BY_SOUND.get("sand");
            case PLANT -> BY_SOUND.get("grass");
            default -> FALLBACK;
        };
    }

    private static SurfaceMaterial of(List<String> words, SurfaceMaterial material) {
        // these sound like any other stone
        if (words.contains("glazed")) {
            return new SurfaceMaterial(0.15F, 0.2F, SurfaceKind.BRICK);
        }

        if (words.contains("powder")) {
            return material;
        }

        if (words.contains("concrete")) {
            return new SurfaceMaterial(0.55F, material.relief, material.kind);
        }

        if (words.contains("terracotta")) {
            return new SurfaceMaterial(0.8F, material.relief, material.kind);
        }

        if (words.contains("leaves")) {
            return new SurfaceMaterial(0.85F, 0.3F, SurfaceKind.PLANT);
        }

        if (words.contains("polished") || words.contains("smooth")) {
            return new SurfaceMaterial(Math.min(material.roughness, 0.4F), material.relief, material.kind);
        }

        return material;
    }

    /** With what the player set for its kind. */
    SurfaceMaterial adjusted(float reliefOfKind, float roughnessOfKind) {
        return new SurfaceMaterial(Math.clamp(roughness * roughnessOfKind, 0.0F, 1.0F), relief, shape, kind, reliefOfKind);
    }

    /** For heights that come from a resource pack, which mean what they say. */
    SurfaceMaterial withGivenHeights() {
        return new SurfaceMaterial(roughness, relief, shape, SurfaceKind.GIVEN, 1.0F);
    }

    /** How much of what is drawn on a texture is taken for slopes, below 0 if it is turned over. */
    float grain() {
        return relief * kind.grain * strength;
    }
}
