package com.thenathe.headroom.network.client;

/** The queue of packets that arrived, which can stop halfway. */
public interface BudgetedPackets {
    /** Handles packets until the budget is spent, always in the order they arrived. True when some are left. */
    boolean headroom$handleWithin(PacketBudget budget);
}
