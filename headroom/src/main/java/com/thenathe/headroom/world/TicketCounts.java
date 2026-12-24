package com.thenathe.headroom.world;

/** What {@code world.quiet_tickets} did in one dimension, for checks: the tickets of each are counted down on their own. */
public interface TicketCounts {
    /** Ticks in which nothing had to be looked at. */
    long headroom$countsLeftOut();

    /** Ticks in which only the chunks with a ticket that can run out were looked at. */
    long headroom$shortCounts();

    /** Ticks in which every chunk was looked at. */
    long headroom$fullCounts();
}
