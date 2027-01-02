package com.thenathe.lightwork.engine.client;

/** An entity, or a frame's picture of one, that remembers which of its small parts are left out. */
public interface DetailHolder {
    byte lightwork$leftOut();

    void lightwork$leaveOut(byte parts);
}
