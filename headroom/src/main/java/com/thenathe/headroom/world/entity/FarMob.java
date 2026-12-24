package com.thenathe.headroom.world.entity;

/** A mob that can be so far from every player that it thinks less, see {@code world.far_mob_ai}. */
public interface FarMob {
    boolean headroom$isFar();
}
