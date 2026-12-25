package com.thenathe.litelights.render.feature.weather.snow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The visual snow asks the light and the season before it looks through what is over a block. That
 * is only a matter of speed: a spot gets the snow it gets when both are asked of it, in any order.
 */
class SnowOrderTest {
    private static final BlockPos POS = new BlockPos(5, 70, 9);
    private static ClientLevel level;

    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private final Map<BlockPos, Integer> light = new HashMap<>();
    private final BlockAndLightGetter world = (BlockAndLightGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
        new Class<?>[] {BlockAndLightGetter.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getBlockState" -> blocks.getOrDefault((BlockPos) args[0], Blocks.AIR.defaultBlockState());
            case "getFluidState" -> blocks.getOrDefault((BlockPos) args[0], Blocks.AIR.defaultBlockState()).getFluidState();
            case "getBrightness" -> light.getOrDefault((BlockPos) args[1], 15);
            case "getBlockEntity" -> null;
            case "getHeight" -> 384;
            case "getMinY" -> -64;
            default -> method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : null;
        });

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // Only ever handed on to the climate below, which doesn't look at it.
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        level = (ClientLevel) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ClientLevel.class);
    }

    private static SnowState snow(boolean cold, float... shares) {
        SnowClimate climate = new SnowClimate() {
            @Override
            public int area(ClientLevel level, Holder<Biome> biome) {
                return 0;
            }

            @Override
            public boolean coldEnough(ClientLevel level, Holder<Biome> biome, BlockPos pos) {
                return cold;
            }

            @Override
            public SnowShares shares(ClientLevel level) {
                return SnowShares.NONE;
            }
        };
        return new SnowState(true, true, SnowShares.everywhere(shares), false, climate, RealSnow.BetterSnow.ABSENT, level, null);
    }

    private void scatter(Random random) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState[] hosts = {Blocks.OAK_FENCE.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState(),
            Blocks.STONE_SLAB.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), Blocks.RAIL.defaultBlockState(),
            Blocks.COBBLESTONE_WALL.defaultBlockState(), Blocks.STONE.defaultBlockState()};
        BlockState[] over = {air, air, air, air, air, air, Blocks.OAK_FENCE.defaultBlockState(), Blocks.GLASS.defaultBlockState(),
            Blocks.TORCH.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState()};
        BlockState[] under = {Blocks.STONE.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), air,
            Blocks.STONE_SLAB.defaultBlockState()};
        blocks.clear();
        light.clear();
        blocks.put(POS, hosts[random.nextInt(hosts.length)]);
        blocks.put(POS.below(), under[random.nextInt(under.length)]);
        if (random.nextInt(2) == 0) {
            blocks.put(POS.above(1 + random.nextInt(4)), over[random.nextInt(over.length)]);
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (random.nextInt(2) == 0) {
                blocks.put(POS.relative(side), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + random.nextInt(8)));
            }
        }
        light.put(POS, random.nextInt(3) == 0 ? 14 : 15);
        light.put(POS.above(), random.nextInt(3) == 0 ? 0 : 15);
    }

    @Test
    void everySpotGetsTheSnowItGetsWithTheTestsTheOtherWayRound() {
        Random random = new Random(26);
        SnowState[] seasons = {snow(true, 1.0f, 0.5f), snow(true, 0.5f), snow(true), snow(false), snow(false, 1.0f)};
        int atBase = 0;
        int onTop = 0;
        int onRails = 0;
        for (int i = 0; i < 20000; i++) {
            scatter(random);
            SnowState snow = seasons[random.nextInt(seasons.length)];
            BlockState state = blocks.get(POS);
            boolean baseOpen = FakeSnow.baseOpen(snow, world, POS, state);
            int base = !baseOpen ? 0
                : FakeSnow.meetNeighbours(FakeSnow.layers(snow, world, null, POS, POS, false), world, POS);
            assertEquals(base, FakeSnow.atBase(snow, world, null, POS, state, false), () -> "base " + blocks + light);
            int top = FakeSnow.openSurfaces(world, POS, state) == null ? 0 : FakeSnow.onOpenTop(snow, world, null, POS, false);
            assertEquals(top, FakeSnow.onTop(snow, world, null, POS, false), () -> "top " + blocks + light);
            int rail = light.get(POS) < 15 ? base
                : !baseOpen ? 0 : Math.max(base, Math.min(RailSnow.layersBeside(world, POS), SnowLayerRule.MOST_LAYERS));
            assertEquals(rail, RailSnow.layers(snow, world, null, POS, state, false), () -> "rail " + blocks + light);
            atBase += base > 0 ? 1 : 0;
            onTop += top > 0 ? 1 : 0;
            onRails += rail > 0 ? 1 : 0;
        }
        assertTrue(atBase > 1000 && onTop > 1000 && onRails > 1000, "all of them are covered: " + atBase + " " + onTop + " " + onRails);
    }
}
