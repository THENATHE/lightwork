package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Predicted land whose structures were made with other rules: only the list of tiles with features goes, never the land. */
class StructuresMadeWithTest {
    @TempDir
    Path folder;

    @Test
    void otherStructuresForgetWhichTilesHaveFeaturesAndNothingElse() throws IOException {
        Path features = folder.resolve(PredictedLand.DECORATED_FILE);
        Path land = folder.resolve("region.0.0.far");
        Files.writeString(land, "land");
        Files.writeString(features, "tiles");
        assertTrue(PredictedLand.forgetOldStructures(folder, "one"), "land from before there was a file");
        assertFalse(Files.exists(features));

        Files.writeString(features, "tiles");
        assertFalse(PredictedLand.forgetOldStructures(folder, "one"), "the same structures keep them");
        assertTrue(Files.exists(features));

        assertTrue(PredictedLand.forgetOldStructures(folder, "two"));
        assertFalse(Files.exists(features));
        assertEquals("land", Files.readString(land));

        Files.writeString(features, "tiles");
        Files.write(folder.resolve(PredictedLand.STRUCTURES_FILE), new byte[] {(byte) 0xFF, (byte) 0xFE});
        assertTrue(PredictedLand.forgetOldStructures(folder, "two"), "a file that can't be read counts as other structures");
    }

    @Test
    void aNewPredictionHasNothingToForget() throws IOException {
        Path fresh = folder.resolve("new");
        assertFalse(PredictedLand.forgetOldStructures(fresh, "one"));
        assertFalse(PredictedLand.forgetOldStructures(fresh, "one"));
        assertEquals("one", Files.readString(fresh.resolve(PredictedLand.STRUCTURES_FILE)).strip());
    }
}
