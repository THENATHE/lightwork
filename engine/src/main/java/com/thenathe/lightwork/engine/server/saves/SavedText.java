package com.thenathe.lightwork.engine.server.saves;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Takes the place of the writer that the game opens for a file. The game writes and closes it as always, and the text is
 * handed over once it is closed. If the game breaks off in the middle, the file stays as it is.
 */
public final class SavedText extends BufferedWriter {
    private final Path file;
    private final StringWriter text;
    private boolean isWhole;
    private boolean isClosed;

    public SavedText(Path file) {
        this(file, new StringWriter());
    }

    private SavedText(Path file, StringWriter text) {
        super(text);
        this.file = file;
        this.text = text;
    }

    /** Once the game has written everything. */
    public void markWhole() {
        isWhole = true;
    }

    @Override
    public void close() throws IOException {
        super.close();
        if (isWhole && !isClosed) {
            PlayerFiles.save(new FileSave.Text(PlayerFiles.key(file), text.toString().getBytes(StandardCharsets.UTF_8)));
        }
        isClosed = true;
    }
}
