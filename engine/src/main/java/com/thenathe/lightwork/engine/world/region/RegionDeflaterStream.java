package com.thenathe.lightwork.engine.world.region;

import com.thenathe.lightwork.engine.core.Counter;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Packs a chunk like the game does, with a deflater that is kept for the next chunk of the same thread. A new one takes a
 * quarter of a megabyte, which the game sets up and throws away for every chunk.
 */
public final class RegionDeflaterStream extends DeflaterOutputStream {
    public static final int FAST_LEVEL = 1;

    private static final Counter REUSED = Counter.of("world.region_deflate.reused");
    private static final Counter MADE = Counter.of("world.region_deflate.made");
    private static final int BUFFER = 8192;
    /** The deflater that a thread doesn't need at the moment. */
    private static final ThreadLocal<Deflater> IDLE = new ThreadLocal<>();

    private boolean isClosed;

    public RegionDeflaterStream(OutputStream output, int level) {
        super(output, take(level), BUFFER);
    }

    private static Deflater take(int level) {
        Deflater deflater = IDLE.get();
        IDLE.remove();
        if (deflater == null) {
            MADE.add();
            return new Deflater(level);
        }
        REUSED.add();
        deflater.reset();
        deflater.setLevel(level);
        return deflater;
    }

    @Override
    public void write(byte[] bytes, int from, int length) throws IOException {
        if (isClosed) {
            throw new IOException("This chunk has been written already");
        }
        super.write(bytes, from, length);
    }

    @Override
    public void close() throws IOException {
        if (isClosed) {
            return;
        }
        try {
            super.close();
        } finally {
            isClosed = true;
            if (IDLE.get() == null) {
                IDLE.set(def);
            } else {
                def.end();
            }
        }
    }
}
