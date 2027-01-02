package com.thenathe.litelights.render.feature.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A server's structure rules put into this game's own copy of the world generation: structures
 * start where the server's do, and every kind of mismatch costs the one entry it is in
 * (docs/FAR-TERRAIN-API.md, "What best effort means").
 */
class ServerRulesTest {
    private static final long SEED = 20261125L;
    private static final LevelHeightAccessor HEIGHTS = LevelHeightAccessor.create(-64, 384);

    @BeforeAll
    static void load() {
        VanillaGenerationData.readyBlocks();
    }

    // --- The server's own rules ---

    @Test
    void theSameRulesChangeNothing() throws IOException {
        InstalledGenerationData here = VanillaGenerationData.fresh();
        String before = GenerationFingerprint.of(here.lookups(), here.packs()).hash();
        assertEquals(Set.of(), here.follow(sent(VanillaGenerationData.get())));
        assertEquals(before, GenerationFingerprint.of(here.lookups(), here.packs()).hash(), "tags stay tags");
        assertTrue(here.inputsFor("minecraft:overworld", SEED).orElseThrow().draws().isEmpty());
    }

    /** The five kinds of change a mod such as Bylaws makes, by hand, in a server's registries. */
    @Test
    void structuresStartWhereTheServersDo() throws IOException {
        InstalledGenerationData server = VanillaGenerationData.fresh();
        edit(server);
        InstalledGenerationData here = VanillaGenerationData.fresh();
        GenerationFingerprint theirs = GenerationFingerprint.of(server.lookups(), server.packs());
        assertFalse(GenerationFingerprint.of(here.lookups(), here.packs()).differences(theirs).isEmpty(), "different before");
        assertEquals(Set.of(), here.follow(sent(server)));
        assertEquals(List.of(), GenerationFingerprint.of(here.lookups(), here.packs()).differences(theirs), "and nothing for the notice to say after");

        PredictionInputs there = inputs(server);
        PredictionInputs mine = inputs(here);
        ChunkGeneratorStructureState serverState = state(there);
        ChunkGeneratorStructureState state = state(mine);
        int places = 0;
        for (Holder<StructureSet> set : serverState.possibleStructureSets()) {
            if (set.value().placement() instanceof ConcentricRingsStructurePlacement) {
                continue;
            }
            StructurePlacement own = mine.access().lookupOrThrow(Registries.STRUCTURE_SET).getValueOrThrow(set.unwrapKey().orElseThrow()).placement();
            for (int z = -300; z <= 300; z++) {
                for (int x = -300; x <= 300; x++) {
                    boolean starts = set.value().placement().isStructureChunk(serverState, x, z);
                    assertEquals(starts, own.isStructureChunk(state, x, z), set.getRegisteredName() + " at " + x + ", " + z);
                    places += starts ? 1 : 0;
                }
            }
        }
        List<String> real = starts(there, 3000);
        List<String> predicted = starts(mine, 3000);
        assertEquals(real, predicted);
        assertTrue(real.stream().anyMatch(start -> start.startsWith("minecraft:village")), "villages among " + real);
        assertTrue(real.stream().noneMatch(start -> start.startsWith("minecraft:igloo")), "the removed structure is gone");
        assertNotEquals(real, starts(VanillaGenerationData.get().inputsFor("minecraft:overworld", SEED).orElseThrow(), 3000), "not where vanilla's own are");
        System.out.println("Structure places the same as the server's: " + places + " over 600 by 600 chunks; structures laid out alike: " + real.size());
    }

    @Test
    void theLandIsTheSameLandWhateverTheStructures() throws IOException {
        InstalledGenerationData server = VanillaGenerationData.fresh();
        edit(server);
        GenerationFingerprint vanilla = GenerationFingerprint.of(VanillaGenerationData.get().lookups(), VanillaGenerationData.get().packs());
        GenerationFingerprint edited = GenerationFingerprint.of(server.lookups(), server.packs());
        assertEquals(vanilla.landHash(), edited.landHash());
        assertNotEquals(vanilla.structureHash(), edited.structureHash());
        java.util.Map<String, String> otherLand = new java.util.TreeMap<>(vanilla.entries());
        otherLand.put("registry:minecraft:worldgen/noise_settings:minecraft", "another sea level");
        assertNotEquals(vanilla.landHash(), GenerationFingerprint.of(otherLand).landHash());
        assertEquals(vanilla.structureHash(), GenerationFingerprint.of(otherLand).structureHash());
    }

    // --- A structure this game doesn't have ---

    /**
     * The server's villages also choose swamp huts; here the huts are another mod's that isn't
     * installed. Every village still stands where the server's does, and only the huts are missing.
     */
    @Test
    void aStructureThisGameLacksKeepsItsShareOfTheChoice() throws IOException {
        InstalledGenerationData server = VanillaGenerationData.fresh();
        addHutsToVillages(server);
        JsonObject rules = json(server);
        JsonArray choice = set(rules, "minecraft:villages").getAsJsonArray("structures");
        choice.get(choice.size() - 1).getAsJsonObject().addProperty("structure", "othermod:hut");
        rules.getAsJsonObject("structure_biomes").add("othermod:hut", rules.getAsJsonObject("structure_biomes").get("minecraft:swamp_hut"));

        InstalledGenerationData here = VanillaGenerationData.fresh();
        assertEquals(Set.of("structure othermod:hut: not in this game, its places stay empty"), here.follow(read(rules)));
        PredictionInputs mine = inputs(here);
        assertEquals(6, mine.draws().get(BuiltinStructureSets.VILLAGES).size());
        assertEquals(5, here.generationRegistries().lookupOrThrow(Registries.STRUCTURE_SET).getValueOrThrow(BuiltinStructureSets.VILLAGES).structures().size());
        // The set of huts alone is as it was on both sides; only those of the villages' set are missing here.
        Predicted real = villagesAndOthers(starts(inputs(server), 4000));
        Predicted predicted = villagesAndOthers(starts(mine, 4000));
        assertEquals(real.villages(), predicted.villages());
        assertTrue(real.others().containsAll(predicted.others()) && real.others().size() > predicted.others().size(),
            real.others().size() + " others there, " + predicted.others().size() + " here");
        assertFalse(mine.drawsText().isEmpty());
        assertEquals("", inputs(VanillaGenerationData.get()).drawsText());
    }

    // --- Rows of "What best effort means" ---

    @Test
    void withoutSetsOrBiomesThisGamesOwnStay() throws IOException {
        InstalledGenerationData here = VanillaGenerationData.fresh();
        String before = GenerationRules.of(here.lookups()).hash();
        assertEquals(Set.of(), here.follow(GenerationRulesTest.read("{\"format\": 99, \"something_new\": {}}")));
        assertEquals(before, GenerationRules.of(here.lookups()).hash());
    }

    @Test
    void aBrokenSetKeepsItsOwnAndTheRestApplies() throws IOException {
        Set<String> leftOut = follow(rules -> {
            rules.getAsJsonObject("structure_sets").addProperty("minecraft:igloos", "broken");
            respace(rules, 51, 12);
        }, here -> {
            assertEquals(own(BuiltinStructureSets.IGLOOS), written(here, BuiltinStructureSets.IGLOOS));
            assertEquals(51, villages(here).spacing());
        });
        assertEquals(Set.of("structure set minecraft:igloos: isn't a structure set"), leftOut);
    }

    @Test
    void unknownFieldsAreIgnored() throws IOException {
        assertEquals(Set.of(), follow(rules -> {
            respace(rules, 51, 12);
            placement(rules, "minecraft:villages").addProperty("ring_of_fire", true);
            set(rules, "minecraft:villages").addProperty("since", "27.1");
        }, here -> assertEquals(51, villages(here).spacing())));
    }

    @Test
    void anUnknownPlacementKeepsThisGamesWithTheServersStructures() throws IOException {
        Set<String> leftOut = follow(rules -> {
            placement(rules, "minecraft:villages").addProperty("type", "othermod:spiral");
            set(rules, "minecraft:villages").getAsJsonArray("structures").remove(0);
        }, here -> {
            assertEquals(34, villages(here).spacing());
            assertEquals(4, here.generationRegistries().lookupOrThrow(Registries.STRUCTURE_SET).getValueOrThrow(BuiltinStructureSets.VILLAGES)
                .structures().size());
        });
        assertEquals(1, leftOut.size());
        assertTrue(leftOut.iterator().next().startsWith("structure set minecraft:villages: its placement can't be read, its own is kept"), leftOut.toString());
    }

    @Test
    void aSpacingTheGameRefusesKeepsThisGames() throws IOException {
        Set<String> leftOut = follow(rules -> respace(rules, 10, 12), here -> assertEquals(34, villages(here).spacing()));
        assertEquals(1, leftOut.size(), leftOut.toString());
    }

    @Test
    void anExclusionZoneWithASetThisGameLacksIsDroppedAlone() throws IOException {
        Set<String> leftOut = follow(rules -> {
            respace(rules, 51, 12);
            placement(rules, "minecraft:villages").add("exclusion_zone", JsonParser.parseString("{\"other_set\": \"othermod:towers\", \"chunk_count\": 10}"));
        }, here -> {
            assertEquals(51, villages(here).spacing(), "the rest of the placement is the server's");
            assertFalse(written(here, BuiltinStructureSets.VILLAGES).contains("exclusion_zone"));
            assertTrue(written(here, BuiltinStructureSets.PILLAGER_OUTPOSTS).contains("exclusion_zone"), "another set's own zone stays");
        });
        assertEquals(1, leftOut.size());
        assertTrue(leftOut.iterator().next().contains("its exclusion zone can't be used"), leftOut.toString());
    }

    @Test
    void aSetThisGameLacksIsSkipped() throws IOException {
        assertEquals(Set.of(), follow(rules -> {
            rules.getAsJsonObject("structure_sets").add("othermod:towers", set(rules, "minecraft:villages").deepCopy());
            respace(rules, 51, 12);
        }, here -> assertEquals(51, villages(here).spacing())));
    }

    @Test
    void aSetTheServerLacksIsEmptiedUnlessItCouldntBeWritten() throws IOException {
        assertEquals(Set.of(), follow(rules -> {
            rules.getAsJsonObject("structure_sets").remove("minecraft:villages");
            rules.getAsJsonObject("structure_sets").remove("minecraft:igloos");
            rules.getAsJsonArray("unreadable").add("minecraft:igloos");
        }, here -> {
            assertTrue(here.generationRegistries().lookupOrThrow(Registries.STRUCTURE_SET).getValueOrThrow(BuiltinStructureSets.VILLAGES).structures().isEmpty());
            assertEquals(own(BuiltinStructureSets.IGLOOS), written(here, BuiltinStructureSets.IGLOOS));
            assertTrue(starts(inputs(here), 2500).stream().noneMatch(start -> start.startsWith("minecraft:village")));
        }));
    }

    @Test
    void biomesThisGameLacksAreSkipped() throws IOException {
        Set<String> leftOut = follow(rules -> {
            rules.getAsJsonObject("structure_biomes").add("minecraft:village_plains", JsonParser.parseString("[\"othermod:heath\", \"minecraft:desert\"]"));
            rules.getAsJsonObject("structure_biomes").add("minecraft:igloo", JsonParser.parseString("[\"othermod:heath\"]"));
            rules.getAsJsonObject("structure_biomes").addProperty("minecraft:swamp_hut", 3);
        }, here -> {
            assertEquals(List.of("minecraft:desert"), biomes(here, BuiltinStructures.VILLAGE_PLAINS));
            assertEquals(List.of(), biomes(here, BuiltinStructures.IGLOO));
            assertEquals(biomes(VanillaGenerationData.get(), BuiltinStructures.SWAMP_HUT), biomes(here, BuiltinStructures.SWAMP_HUT));
            assertTrue(starts(inputs(here), 3000).stream().noneMatch(start -> start.startsWith("minecraft:igloo")), "nowhere to stand");
        });
        assertEquals(Set.of("biome othermod:heath: not in this game", "structure minecraft:swamp_hut: its biomes aren't a list"), leftOut);
    }

    @Test
    void brokenEntriesOfAChoiceAreDroppedAlone() throws IOException {
        Set<String> leftOut = follow(rules -> {
            JsonArray choice = set(rules, "minecraft:villages").getAsJsonArray("structures");
            choice.add("not an entry");
            choice.add(JsonParser.parseString("{\"structure\": \"othermod:hut\"}"));
            set(rules, "minecraft:igloos").remove("structures");
            set(rules, "minecraft:swamp_huts").getAsJsonArray("structures").get(0).getAsJsonObject().addProperty("weight", Integer.MAX_VALUE);
            set(rules, "minecraft:swamp_huts").getAsJsonArray("structures").add(JsonParser.parseString("{\"structure\": \"minecraft:igloo\", \"weight\": 9}"));
        }, here -> {
            assertEquals(own(BuiltinStructureSets.VILLAGES), written(here, BuiltinStructureSets.VILLAGES));
            assertEquals(own(BuiltinStructureSets.IGLOOS), written(here, BuiltinStructureSets.IGLOOS));
            assertEquals(own(BuiltinStructureSets.SWAMP_HUTS), written(here, BuiltinStructureSets.SWAMP_HUTS));
        });
        assertEquals(4, leftOut.size(), leftOut.toString());
    }

    // --- Pieces ---

    private interface Check {
        void see(InstalledGenerationData here);
    }

    /** Vanilla's rules, changed by hand on the way, followed by a game with vanilla's packs; returns what it left out. */
    private static Set<String> follow(Consumer<JsonObject> change, Check check) throws IOException {
        JsonObject rules = json(VanillaGenerationData.get());
        change.accept(rules);
        InstalledGenerationData here = VanillaGenerationData.fresh();
        Set<String> leftOut = here.follow(read(rules));
        check.see(here);
        return leftOut;
    }

    private static GenerationRules sent(InstalledGenerationData server) throws IOException {
        return GenerationRules.unpack(GenerationRules.of(server.lookups()).pack());
    }

    private static JsonObject json(InstalledGenerationData data) throws IOException {
        GenerationRules rules = sent(data);
        JsonObject root = new JsonObject();
        root.add("structure_sets", rules.structureSets());
        root.add("structure_biomes", rules.structureBiomes());
        root.add("unreadable", new JsonArray());
        return root;
    }

    private static GenerationRules read(JsonObject rules) throws IOException {
        return GenerationRulesTest.read(rules.toString());
    }

    private static JsonObject set(JsonObject rules, String id) {
        return rules.getAsJsonObject("structure_sets").getAsJsonObject(id);
    }

    private static JsonObject placement(JsonObject rules, String set) {
        return set(rules, set).getAsJsonObject("placement");
    }

    private static void respace(JsonObject rules, int spacing, int separation) {
        placement(rules, "minecraft:villages").addProperty("spacing", spacing);
        placement(rules, "minecraft:villages").addProperty("separation", separation);
    }

    private static RandomSpreadStructurePlacement villages(InstalledGenerationData data) {
        return (RandomSpreadStructurePlacement) data.generationRegistries().lookupOrThrow(Registries.STRUCTURE_SET)
            .getValueOrThrow(BuiltinStructureSets.VILLAGES).placement();
    }

    private static String written(InstalledGenerationData data, ResourceKey<StructureSet> set) {
        return GenerationRules.of(data.lookups()).structureSets().get(set.identifier().toString()).toString();
    }

    private static String own(ResourceKey<StructureSet> set) {
        return written(VanillaGenerationData.get(), set);
    }

    private static List<String> biomes(InstalledGenerationData data, ResourceKey<Structure> structure) {
        return data.generationRegistries().lookupOrThrow(Registries.STRUCTURE).getValueOrThrow(structure).biomes().stream().map(Holder::getRegisteredName)
            .toList();
    }

    private static PredictionInputs inputs(InstalledGenerationData data) {
        return data.inputsFor("minecraft:overworld", SEED).orElseThrow();
    }

    private static ChunkGeneratorStructureState state(PredictionInputs inputs) {
        return inputs.generator().createState(inputs.access().lookupOrThrow(Registries.STRUCTURE_SET), inputs.randomState(), inputs.seed());
    }

    private static List<String> starts(PredictionInputs inputs, int reach) {
        List<String> starts = new ArrayList<>();
        for (StructureStart start : new StructureStarts(inputs, HEIGHTS).touching(-reach, -reach, reach, reach)) {
            starts.add(inputs.access().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure()) + " " + start.getChunkPos() + " "
                + start.getBoundingBox() + " " + start.getPieces().size());
        }
        return starts;
    }

    private record Predicted(List<String> villages, List<String> others) {
    }

    private static Predicted villagesAndOthers(List<String> starts) {
        return new Predicted(starts.stream().filter(start -> start.startsWith("minecraft:village")).toList(),
            starts.stream().filter(start -> !start.startsWith("minecraft:village")).toList());
    }

    private static Holder.Reference<StructureSet> set(InstalledGenerationData data, ResourceKey<StructureSet> key) {
        return data.generationRegistries().lookupOrThrow(Registries.STRUCTURE_SET).getOrThrow(key);
    }

    private static Holder.Reference<Structure> structure(InstalledGenerationData data, ResourceKey<Structure> key) {
        return data.generationRegistries().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
    }

    /** Another spacing, a structure removed, a set merged into another, more biomes for a structure, and a set kept away from the villages. */
    private static void edit(InstalledGenerationData server) {
        Holder.Reference<StructureSet> villages = set(server, BuiltinStructureSets.VILLAGES);
        int salt = 10387312;
        villages.value = new StructureSet(villages.value().structures(), new RandomSpreadStructurePlacement(51, 12, RandomSpreadType.LINEAR, salt));
        Holder.Reference<StructureSet> igloos = set(server, BuiltinStructureSets.IGLOOS);
        igloos.value = new StructureSet(List.of(), igloos.value().placement());
        Holder.Reference<StructureSet> huts = set(server, BuiltinStructureSets.SWAMP_HUTS);
        Holder.Reference<StructureSet> temples = set(server, BuiltinStructureSets.JUNGLE_TEMPLES);
        List<StructureSet.StructureSelectionEntry> merged = new ArrayList<>(huts.value().structures());
        merged.addAll(temples.value().structures());
        huts.value = new StructureSet(merged, new RandomSpreadStructurePlacement(net.minecraft.core.Vec3i.ZERO,
            AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0f, 14357620,
            Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(villages, 10)), 24, 8, RandomSpreadType.LINEAR));
        temples.value = new StructureSet(List.of(), temples.value().placement());
        var biomes = server.generationRegistries().lookupOrThrow(Registries.BIOME);
        Structure hut = structure(server, BuiltinStructures.SWAMP_HUT).value();
        List<Holder<Biome>> more = new ArrayList<>(hut.biomes().stream().toList());
        more.add(biomes.getOrThrow(Biomes.FOREST));
        more.add(biomes.getOrThrow(Biomes.PLAINS));
        hut.settings = new Structure.StructureSettings(HolderSet.direct(more), hut.settings.spawnOverrides(), hut.settings.step(), hut.settings.terrainAdaptation());
    }

    private static void addHutsToVillages(InstalledGenerationData server) {
        edit(server);
        Holder.Reference<StructureSet> villages = set(server, BuiltinStructureSets.VILLAGES);
        List<StructureSet.StructureSelectionEntry> entries = new ArrayList<>(villages.value().structures());
        entries.add(new StructureSet.StructureSelectionEntry(structure(server, BuiltinStructures.SWAMP_HUT), 3));
        villages.value = new StructureSet(entries, villages.value().placement());
    }
}
