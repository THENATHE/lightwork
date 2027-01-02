package com.thenathe.lightwork.engine.server.saves;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributeView;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** The contents of one file, ready to be written by any thread. */
sealed interface FileSave {
    /**
     * A file as it was left.
     *
     * @param before what the backup beside it has, or null if there is none or it isn't known
     */
    record Written(byte[] digest, byte @Nullable [] before, long size, FileTime time) {
        /** Not if somebody else wrote to the file in the meantime, such as from a backup of the world. */
        boolean isStillIn(Path file) {
            try {
                BasicFileAttributes now = Files.readAttributes(file, BasicFileAttributes.class);
                return now.size() == size && now.lastModifiedTime().equals(time);
            } catch (IOException isGone) {
                return false;
            }
        }
    }

    Path file();

    /** What a reader of the file gets, so without the compression. */
    byte[] contents();

    void write() throws IOException;

    byte[] readBack() throws IOException;

    boolean wouldChangeNothing(Written last);

    /** After {@link #write}. {@code replaced} is what was in the file before it, or null if that isn't known. */
    default Written describe(@Nullable Written replaced) throws IOException {
        BasicFileAttributes now = Files.readAttributes(file(), BasicFileAttributes.class);
        return new Written(digest(contents()), replaced == null ? null : replaced.digest(), now.size(), now.lastModifiedTime());
    }

    private static byte[] digest(byte[] contents) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(contents);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /**
     * The player's own file, which the game keeps the last version of as {@code .dat_old}.
     *
     * @param temporary made by the game, still empty
     */
    record PlayerData(Path file, byte[] contents, Path temporary, Path backup) implements FileSave {
        static PlayerData of(Path file, CompoundTag data, Path temporary, Path backup) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(16 * 1024);
            NbtIo.write(data, new DataOutputStream(bytes));
            return new PlayerData(PlayerFiles.key(file), bytes.toByteArray(), temporary, backup);
        }

        @Override
        public void write() throws IOException {
            try (OutputStream out = new GZIPOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.DSYNC)), 8192)) {
                out.write(contents);
            }
            if (!replaceWithoutGap() && !Util.safeReplaceOrMoveFile(file, temporary, backup, false)) {
                throw new IOException("the new file couldn't be put in the place of the old one");
            }
        }

        /**
         * The game moves the old file away before it puts the new one there, and a crash in between leaves only the backup.
         * Here the backup is a second name for the old file, so there is a whole file at any moment. Not every disk can do that.
         */
        private boolean replaceWithoutGap() {
            Path secondName = temporary.resolveSibling(temporary.getFileName() + "_old");
            try {
                if (Files.exists(file)) {
                    Files.createLink(secondName, file);
                    Files.move(secondName, backup, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                }
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException | UnsupportedOperationException problem) {
                return false;
            } finally {
                try {
                    // still there if the backup already was the same file, after a crash between the two moves
                    Files.deleteIfExists(secondName);
                } catch (IOException problem) {
                    // it does no harm
                }
            }
        }

        @Override
        public byte[] readBack() throws IOException {
            try (InputStream in = new GZIPInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                return in.readAllBytes();
            }
        }

        /** The backup has to be the same as well, as the game would make one of the file as it is. */
        @Override
        public boolean wouldChangeNothing(Written last) {
            if (last.before() == null || !Arrays.equals(last.before(), last.digest()) || !Arrays.equals(last.digest(), digest(contents))
                    || !last.isStillIn(file) || !Files.exists(backup)) {
                return false;
            }
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException problem) {
                // the game leaves them behind too when it is stopped at the wrong moment
            }
            return true;
        }
    }

    /** Statistics and advancements. The game writes over these, and a crash in the middle of it leaves half a file. */
    record Text(Path file, byte[] contents) implements FileSave {
        @Override
        public void write() throws IOException {
            // someone may have put a link to another place there, which writing over the file follows
            Path target = Files.isSymbolicLink(file) ? file.toRealPath() : file;
            Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
            try (OutputStream out = Files.newOutputStream(temporary,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.DSYNC)) {
                out.write(contents);
            }
            keepPermissions(target, temporary);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }

        private static void keepPermissions(Path from, Path to) throws IOException {
            PosixFileAttributeView view = Files.getFileAttributeView(from, PosixFileAttributeView.class);
            if (view != null && Files.exists(from)) {
                Files.setPosixFilePermissions(to, view.readAttributes().permissions());
            }
        }

        @Override
        public byte[] readBack() throws IOException {
            return Files.readAllBytes(file);
        }

        @Override
        public boolean wouldChangeNothing(Written last) {
            return Arrays.equals(last.digest(), digest(contents)) && last.isStillIn(file);
        }
    }
}
