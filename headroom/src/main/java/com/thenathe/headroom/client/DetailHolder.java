package com.thenathe.headroom.client;

/** An entity, or a frame's picture of one, that remembers which of its small parts are left out. */
public interface DetailHolder {
    byte headroom$leftOut();

    void headroom$leaveOut(byte parts);
}
