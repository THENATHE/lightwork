package com.thenathe.lightwork.lighting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.lighting.resources.LightShadowList;
import com.thenathe.lightwork.lighting.resources.LightShadowRule;
import com.thenathe.lightwork.lighting.resources.ShadowCasters;
import com.thenathe.lightwork.lighting.resources.ShadowGroup;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Without a world there are no tags, so what goes by one, such as ores, is checked in game (list-of-lights and glow-shadows). */
class LightShadowRuleTest {
    @TempDir
    Path folder;

    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static LightShadowList read(Path... packs) {
        List<PackResources> resources = Stream.of(packs)
                .<PackResources>map(path -> new PathPackResources(new PackLocationInfo(path.toString(), Component.empty(), PackSource.DEFAULT, Optional.empty()), path))
                .toList();
        return LightShadowList.read(new MultiPackResourceManager(PackType.CLIENT_RESOURCES, resources));
    }

    private static LightShadowList own() {
        return read(Path.of("src/main/resources"));
    }

    private static LightShadowRule ruleOf(BlockState state) {
        return LightShadowRule.of(state, own(), ShadowGroup.DEFAULTS);
    }

    private static LightShadowRule ruleOf(Block block) {
        return ruleOf(block.defaultBlockState());
    }

    @Test
    @DisplayName("bright lights cast shadows, and dim ones, plants, redstone and lava that flows don't")
    void theRule() {
        assertEquals(LightShadowRule.BRIGHT, ruleOf(Blocks.GLOWSTONE));
        assertEquals(LightShadowRule.BRIGHT, ruleOf(Blocks.SHROOMLIGHT));
        assertEquals(LightShadowRule.BRIGHT, ruleOf(Blocks.CRYING_OBSIDIAN));
        assertEquals(LightShadowRule.BRIGHT, ruleOf(Blocks.FIRE));
        assertEquals(LightShadowRule.BRIGHT, ruleOf(Blocks.NETHER_PORTAL));
        assertEquals(LightShadowRule.BRIGHT, ruleOf(Blocks.END_PORTAL));
        assertEquals(LightShadowRule.DIM, ruleOf(Blocks.MAGMA_BLOCK));
        assertEquals(LightShadowRule.DIM, ruleOf(Blocks.SCULK_CATALYST));
        assertEquals(LightShadowRule.FLOWING, ruleOf(Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 3)));
        assertEquals(LightShadowRule.REDSTONE, ruleOf(Blocks.REDSTONE_TORCH));
        assertEquals(LightShadowRule.SEE_THROUGH, ruleOf(Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, true)));
    }

    @Test
    @DisplayName("the exceptions in the file hold whatever the level")
    void theExceptions() {
        assertEquals(LightShadowRule.LISTED, ruleOf(Blocks.ENCHANTING_TABLE));
        assertEquals(LightShadowRule.LISTED, ruleOf(Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, 3)));
    }

    @Test
    @DisplayName("a row is for every state of its blocks")
    void theRows() {
        BlockState anchor = Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(BlockStateProperties.RESPAWN_ANCHOR_CHARGES, 1);

        for (ShadowGroup group : ShadowGroup.values()) {
            assertEquals(Set.of(ShadowGroup.ENDER_CHEST_AND_BREWING_STAND, ShadowGroup.RESPAWN_ANCHOR, ShadowGroup.VAULTS_AND_TRIAL_SPAWNERS, ShadowGroup.LAVA).contains(group),
                    group.isOnByDefault, group.id);
        }

        assertEquals(LightShadowRule.SWITCHED_ON, ruleOf(anchor));
        assertEquals(LightShadowRule.SWITCHED_OFF, LightShadowRule.of(anchor, own(), group -> false));
        assertEquals(LightShadowRule.SWITCHED_ON, ruleOf(Blocks.BREWING_STAND));
        assertEquals(LightShadowRule.SWITCHED_OFF, ruleOf(Blocks.END_ROD));
        assertEquals(LightShadowRule.SWITCHED_ON, ruleOf(Blocks.LAVA));
        assertEquals(LightShadowRule.SWITCHED_OFF, LightShadowRule.of(Blocks.LAVA.defaultBlockState(), own(), group -> false));
        assertEquals(LightShadowRule.SWITCHED_OFF, ruleOf(Blocks.LAVA_CAULDRON));
        assertEquals(LightShadowRule.SWITCHED_OFF, ruleOf(Blocks.SEA_PICKLE));
        assertEquals(LightShadowRule.SWITCHED_OFF, ruleOf(Blocks.SMALL_AMETHYST_BUD));
        assertEquals(LightShadowRule.SWITCHED_ON, LightShadowRule.of(Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), own(), group -> true));
    }

    @Test
    @DisplayName("a higher pack changes one block in one line")
    void aPackOnTop() throws IOException {
        Path file = folder.resolve("assets/lightwork/rtx/light_shadows.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                {"never": ["minecraft:enchanting_table", "minecraft:glowstone"], "casts": ["minecraft:magma_block"]}""");
        LightShadowList list = read(Path.of("src/main/resources"), folder);
        assertEquals(false, list.casts(Blocks.ENCHANTING_TABLE.defaultBlockState()));
        assertEquals(false, list.casts(Blocks.GLOWSTONE.defaultBlockState()));
        assertEquals(true, list.casts(Blocks.MAGMA_BLOCK.defaultBlockState()));
        assertEquals(true, list.casts(Blocks.LIGHT.defaultBlockState()));
        assertNull(list.casts(Blocks.SEA_LANTERN.defaultBlockState()));
    }

    @Test
    @DisplayName("a lamp has no second one for its shadows, and what gives no light has none")
    void whatIsLoaded() {
        BlockState torch = Blocks.TORCH.defaultBlockState();
        ShadowCasters.load(own(), ShadowGroup.DEFAULTS, Set.of(torch));
        assertFalse(ShadowCasters.casters().containsKey(torch));
        assertFalse(ShadowCasters.isWithoutShadows(torch));
        assertFalse(ShadowCasters.casters().containsKey(Blocks.STONE.defaultBlockState()));
        assertFalse(ShadowCasters.casters().containsKey(Blocks.RESPAWN_ANCHOR.defaultBlockState()), "without charges it is dark");

        var glowstone = ShadowCasters.casters().get(Blocks.GLOWSTONE.defaultBlockState());
        assertEquals(15, glowstone.level());
        assertTrue(glowstone.isFullBlock());
        assertFalse(ShadowCasters.casters().get(Blocks.ENCHANTING_TABLE.defaultBlockState()).isFullBlock());

        var lava = ShadowCasters.casters().get(Blocks.LAVA.defaultBlockState());
        assertTrue(lava.isLiquid());
        assertFalse(lava.isFullBlock(), "it is in the way of no other light");
        assertFalse(ShadowCasters.casters().containsKey(Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1)));

        assertFalse(ShadowCasters.load(own(), ShadowGroup.DEFAULTS, Set.of(torch)), "nothing changed");
        assertTrue(ShadowCasters.load(own(), group -> true, Set.of(torch)), "end rods and others do now");
    }
}
