package com.thenathe.headroom.network.share;

import com.thenathe.headroom.core.Optimization;
import org.jspecify.annotations.Nullable;

/** A packet that is the same for everyone it is sent to, and so can be written once for all of them. */
public interface ShareablePacket {
    /** Before it is sent for the first time, if more than one player gets it. */
    void headroom$share(Optimization row);

    /** Null as long as nobody asked to share it. */
    @Nullable SharedBytes headroom$sharedBytes();
}
