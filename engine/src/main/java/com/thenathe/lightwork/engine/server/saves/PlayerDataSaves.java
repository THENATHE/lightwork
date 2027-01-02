package com.thenathe.lightwork.engine.server.saves;

import com.thenathe.lightwork.engine.server.ServerRows;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;

/** The two halves of the game's save of a player: writing a temporary file and putting it in the place of the old one. */
public final class PlayerDataSaves {
    private static CompoundTag data;
    private static Path temporary;

    private PlayerDataSaves() {
    }

    /** Keeps the data back until {@link #replace}. False if the game has to write the file itself. */
    public static boolean keep(CompoundTag dataToStore, Path temporaryFile) {
        if (!ServerRows.PLAYER_SAVES.isActive()) {
            return false;
        }
        data = dataToStore;
        temporary = temporaryFile;
        return true;
    }

    /** False if there is nothing kept back for this file. */
    public static boolean replace(Path file, Path temporaryFile, Path backup) throws IOException {
        CompoundTag kept = temporaryFile.equals(temporary) ? data : null;
        data = null;
        temporary = null;
        if (kept == null) {
            // a save from before the row was turned off
            PlayerFiles.await(file);
            return false;
        }
        PlayerFiles.save(FileSave.PlayerData.of(file, kept, temporaryFile, backup));
        return true;
    }
}
