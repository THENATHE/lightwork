package com.thenathe.lightwork.engine.client;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Notices when the game runs on the graphics of the processor while the computer has a card of its own. */
public final class GraphicsCards {
    public record Card(String name, boolean isDedicated) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static volatile @Nullable String unusedCard;

    private GraphicsCards() {
    }

    /** With every card the game looked at, and the one it took. */
    public static void chosen(List<Card> found, String name) {
        unusedCard = StartupRows.GPU_HINT.isActive() ? unused(found, name) : null;
        if (unusedCard != null) {
            LOGGER.warn("The game runs on {}, though this computer has a faster {}. Its driver may be missing or too old for Vulkan, or the system "
                    + "starts the game on the other one to save power.", name, unusedCard);
        }
    }

    static @Nullable String unused(List<Card> found, String chosen) {
        List<Card> others = new ArrayList<>(found);
        for (Card card : found) {
            if (card.name().equals(chosen)) {
                if (card.isDedicated()) {
                    return null;
                }
                others.remove(card);
            }
        }
        return others.stream().filter(Card::isDedicated).map(Card::name).findFirst().orElse(null);
    }

    /** The name of the faster card that the game doesn't use, for the settings screen to say so. Null when all is well. */
    public static @Nullable String unusedCard() {
        return unusedCard;
    }
}
