package com.thenathe.lightwork.engine.mixin.server.structure;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.server.ServerRows;
import com.thenathe.lightwork.engine.server.structure.PresenceCache;
import com.thenathe.lightwork.engine.server.structure.SearchThreads;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.storage.ChunkStructureScanner;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureCheck.class)
abstract class StructureCheckMixin implements PresenceCache {
    /** Reads and calculations that the server's thread still had to wait for. */
    @Unique
    private static final Counter WAITED_FOR = Counter.of("server.structure_search.waited_for");
    /** The game forgets all of its {@code chunksWithoutStartsInStorage} at 131072. The largest search looks at 40401 for each placement. */
    @Unique
    private static final int ROOM_FOR_A_SEARCH = 131072 - 2 * 40401;

    @Shadow
    @Final
    private ChunkStructureScanner storageScanner;
    @Shadow
    @Final
    private HolderGetter.Provider registryAccess;
    @Shadow
    @Final
    private StructureTemplateManager structureTemplateManager;
    @Shadow
    @Final
    private ChunkGenerator chunkGenerator;
    @Shadow
    @Final
    private RandomState randomState;
    @Shadow
    @Final
    private LevelHeightAccessor heightAccessor;
    @Shadow
    @Final
    private BiomeSource biomeSource;
    @Shadow
    @Final
    private long seed;
    @Shadow
    @Final
    private Long2ObjectMap<Object2IntMap<Structure>> loadedChunks;
    @Shadow
    @Final
    private Map<Structure, Long2BooleanMap> featureChecks;
    @Shadow
    @Final
    private LongSet chunksWithoutStartsInStorage;

    @Shadow
    protected abstract StructureCheckResult checkStructureInfo(Object2IntMap<Structure> cachedResult, Structure structure, boolean requireUnreferenced);

    @Shadow
    protected abstract void storeFullResults(long posKey, Object2IntMap<Structure> starts);

    @Shadow
    protected abstract boolean canCreateStructure(ChunkPos pos, Structure structure);

    @Override
    public @Nullable StructureCheckResult lightwork$peek(ChunkPos pos, Structure structure, StructurePlacement placement, boolean isUnreferencedOnly) {
        long key = pos.pack();
        Object2IntMap<Structure> known = loadedChunks.get(key);
        if (known != null) {
            return checkStructureInfo(known, structure, isUnreferencedOnly);
        }
        if (!chunksWithoutStartsInStorage.contains(key)) {
            return null;
        }
        if (!placement.applyAdditionalChunkRestrictions(pos.x(), pos.z(), seed)) {
            return StructureCheckResult.START_NOT_PRESENT;
        }
        Long2BooleanMap checks = featureChecks.get(structure);
        if (checks == null || !checks.containsKey(key)) {
            return null;
        }
        return checks.get(key) ? StructureCheckResult.CHUNK_LOAD_NEEDED : StructureCheckResult.START_NOT_PRESENT;
    }

    @Override
    public CompletableFuture<Findings> lightwork$workOut(ChunkPos pos, Iterable<Structure> structures, StructurePlacement placement) {
        return storageScanner.scanStructures(pos).handleAsync((data, problem) -> {
            if (problem != null) {
                return new Findings(pos, null, Map.of(), false);
            }
            Object2IntMap<Structure> saved = data == null ? null : data.parseStructureStartsWithReferenceCount();
            Map<Structure, Boolean> canGenerate = new HashMap<>();
            if (saved == null && placement.applyAdditionalChunkRestrictions(pos.x(), pos.z(), seed)) {
                // the game's own sampler keeps values between calls, so it can't be shared between threads
                Climate.Sampler sampler = randomState.createClimateSampler(SamplerContext.builder().enableCaches().build());
                for (Structure structure : structures) {
                    canGenerate.put(structure, lightwork$canGenerate(pos, structure, sampler));
                }
            }
            return new Findings(pos, saved, canGenerate, true);
        }, SearchThreads.POOL);
    }

    @Unique
    private boolean lightwork$canGenerate(ChunkPos pos, Structure structure, Climate.Sampler sampler) {
        return structure.findValidGenerationPoint(new Structure.GenerationContext(registryAccess, chunkGenerator, biomeSource, sampler, randomState,
                structureTemplateManager, seed, pos, heightAccessor, structure.biomes()::contains)).isPresent();
    }

    @Override
    public void lightwork$remember(Findings findings) {
        long key = findings.pos().pack();
        if (!findings.isReadable() || loadedChunks.containsKey(key)) {
            return;
        }
        if (findings.saved() != null) {
            storeFullResults(key, findings.saved());
            return;
        }
        chunksWithoutStartsInStorage.add(key);
        findings.canGenerate().forEach((structure, found) -> {
            boolean canGenerate = found;
            if (CheckMode.isOn()) {
                canGenerate = CheckMode.compare(ServerRows.STRUCTURE_SEARCH, "whether a structure can be in chunk " + findings.pos(), found,
                        () -> canCreateStructure(findings.pos(), structure));
            }
            featureChecks.computeIfAbsent(structure, added -> new Long2BooleanOpenHashMap()).put(key, canGenerate);
        });
    }

    @Override
    public void lightwork$prepareForSearch() {
        if (chunksWithoutStartsInStorage.size() > ROOM_FOR_A_SEARCH) {
            chunksWithoutStartsInStorage.clear();
        }
    }

    @Inject(method = "canCreateStructure", at = @At("HEAD"))
    private void lightwork$countCalculation(ChunkPos pos, Structure structure, CallbackInfoReturnable<Boolean> info) {
        WAITED_FOR.add();
    }

    @Inject(method = "tryLoadFromStorage", at = @At("HEAD"))
    private void lightwork$countRead(ChunkPos pos, Structure structure, boolean requireUnreferenced, CallbackInfoReturnable<StructureCheckResult> info) {
        WAITED_FOR.add();
    }
}
