package com.thenathe.lightwork.engine.network.share;

import org.jspecify.annotations.Nullable;

/** A packet that is the same for everyone it is sent to, and so can be written once for all of them. */
public interface ShareablePacket {
    /** Before it is sent for the first time, if more than one player gets it. */
    void lightwork$share(Sharing sharing);

    /** Null as long as nobody asked to share it. */
    @Nullable SharedBytes lightwork$sharedBytes();
}
