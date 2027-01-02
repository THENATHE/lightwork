package com.thenathe.lightwork.api;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The folder with what Lightwork stores beside its settings, one in the game's folder and one in each world with far land.
 *
 * <p>Up to 2.2.3 there were two of other names. Whatever asks for the folder first moves their contents here. Nothing is
 * deleted or replaced: a file that is here already stays, and the one of the former folder stays there.
 */
public final class DataFolder {
    private static final Logger LOG = LoggerFactory.getLogger("Lightwork");
    private static final String NAME = "lightwork";
    private static final List<String> FORMER_NAMES = List.of("litelights", "headroom");

    private DataFolder() {
    }

    /** Lightwork's folder in this one. It isn't made, and is the former one until the next start if that can't be moved. */
    public static synchronized Path in(Path parent) {
        Path folder = parent.resolve(NAME);
        for (String name : FORMER_NAMES) {
            Path former = parent.resolve(name);
            if (!Files.isDirectory(former)) {
                continue;
            }
            try {
                moveInto(folder, former);
                LOG.info("Moved what was in {} to {}", former, folder);
            } catch (IOException problem) {
                LOG.warn("Couldn't move {} to {}, trying again at the next start: {}", former, folder, problem.toString());
                if (!Files.exists(folder)) {
                    return former;
                }
            }
        }
        return folder;
    }

    private static void moveInto(Path target, Path source) throws IOException {
        if (!Files.exists(target)) {
            Files.move(source, target);
            return;
        }
        if (!Files.isDirectory(source) || !Files.isDirectory(target)) {
            return;
        }
        List<Path> children;
        try (Stream<Path> listed = Files.list(source)) {
            children = listed.toList();
        }
        for (Path child : children) {
            moveInto(target.resolve(child.getFileName()), child);
        }
        try (Stream<Path> left = Files.list(source)) {
            if (left.findAny().isPresent()) {
                return;
            }
        }
        Files.delete(source);
    }
}
