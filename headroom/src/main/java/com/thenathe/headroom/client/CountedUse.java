package com.thenathe.headroom.client;

/** A pipeline that reports its first use, which has to be cheap to ask as this happens for every draw. */
public interface CountedUse {
    void headroom$use();
}
