package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.core.StartedRows;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.PlayerScoreEntry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CachesTest {
    @BeforeAll
    static void startRows(@TempDir Path folder) {
        StartedRows.withMods(folder);
        assertTrue(ClientRows.TAB_LIST_CACHE.isActive(), "the rows have to be on for these tests");
    }

    @Test
    @DisplayName("friends are put together again only from another list")
    void friends() {
        FriendsCache cache = new FriendsCache();
        List<String> source = List.of("a", "b");
        List<String> made = cache.get(source, () -> new ArrayList<>(List.of("A", "B")));
        assertSame(made, cache.get(source, () -> new ArrayList<>(List.of("A", "B"))));
        // equal, but another list
        assertNotSame(made, cache.get(new ArrayList<>(source), () -> new ArrayList<>(List.of("A", "B"))));
    }

    @Test
    @DisplayName("scores are in the order of the game's sidebar, without the hidden ones")
    void sidebarOrder() {
        List<PlayerScoreEntry> scores = List.of(score("bob", 3), score("#hidden", 9), score("Alice", 3), score("carl", 7), score("Bob", 3));
        assertEquals(List.of("carl", "Alice", "bob", "Bob"), SidebarCache.inOrder(scores).stream().map(PlayerScoreEntry::owner).toList());
    }

    private static PlayerScoreEntry score(String owner, int value) {
        return new PlayerScoreEntry(owner, value, null, null);
    }

    @Test
    @DisplayName("the player list is sorted again after any change to its players or their places")
    void playerList() {
        record Player(String name, TabListCache.Place[] place) {
        }
        TabListCache<Player> cache = new TabListCache<>(player -> player.place[0]);
        Player first = new Player("first", new TabListCache.Place[] {new TabListCache.Place(0, false, "")});
        Player second = new Player("second", new TabListCache.Place[] {new TabListCache.Place(0, false, "")});
        int[] sorts = {0};
        List<Player> listed = new ArrayList<>(List.of(first));
        Runnable ask = () -> cache.get(listed, () -> {
            sorts[0]++;
            return List.copyOf(listed);
        });
        ask.run();
        ask.run();
        assertEquals(1, sorts[0]);
        listed.add(second);
        ask.run();
        ask.run();
        assertEquals(2, sorts[0]);
        second.place[0] = new TabListCache.Place(0, true, "");
        ask.run();
        assertEquals(3, sorts[0]);
        second.place[0] = new TabListCache.Place(0, true, "red");
        ask.run();
        assertEquals(4, sorts[0]);
        listed.remove(first);
        ask.run();
        ask.run();
        assertEquals(5, sorts[0]);
        assertEquals(List.of(second), cache.get(listed, () -> List.of()));
    }

    @Test
    @DisplayName("a change to blocks is noticed in its own chunk and those the box reaches into")
    void blockChanges() {
        AABB box = new AABB(14, 60, -2, 17, 61, 1);
        long before = BlockChanges.stamp(box);
        assertEquals(before, BlockChanges.stamp(box));
        BlockChanges.changed(5, 5);
        assertEquals(before, BlockChanges.stamp(box));
        for (int[] chunk : new int[][] {{0, -1}, {0, 0}, {1, -1}, {1, 0}}) {
            BlockChanges.changed(chunk[0], chunk[1]);
            assertNotEquals(before, BlockChanges.stamp(box));
            before = BlockChanges.stamp(box);
        }
        BlockChanges.changedEverywhere();
        assertNotEquals(before, BlockChanges.stamp(box));
    }

    @Test
    @DisplayName("text is the same only with the same letters, styles, place and colors")
    void textKeys() {
        TextKey key = key("Hello", Style.EMPTY, 3, -1);
        assertEquals(key, key("Hello", Style.EMPTY, 3, -1));
        assertEquals(key.hashCode(), key("Hello", Style.EMPTY, 3, -1).hashCode());
        assertEquals(key, key.copy());
        assertNotEquals(key, key("Hellp", Style.EMPTY, 3, -1));
        assertNotEquals(key, key("Hell", Style.EMPTY, 3, -1));
        assertNotEquals(key, key("Hello", Style.EMPTY.withBold(true), 3, -1));
        assertNotEquals(key, key("Hello", Style.EMPTY, 4, -1));
        assertNotEquals(key, key("Hello", Style.EMPTY, 3, 0xffff0000));
        assertEquals(key("x".repeat(500), Style.EMPTY, 0, 0), key("x".repeat(500), Style.EMPTY, 0, 0));
    }

    @Test
    @DisplayName("a lookup key can be used again after a longer text")
    void textKeyReuse() {
        TextKey key = key("a long piece of text", Style.EMPTY, 3, -1);
        key.start(this, 3, 0, -1, 0, 0);
        fill(key, "Hello", Style.EMPTY);
        assertEquals(key("Hello", Style.EMPTY, 3, -1), key);
    }

    @Test
    @DisplayName("text that changes by itself is not kept")
    void textKeyRefusals() {
        assertTrue(key("Hello", Style.EMPTY, 3, -1).canBeRemembered());
        assertFalse(key("Hello", Style.EMPTY.withObfuscated(true), 3, -1).canBeRemembered());
        Identifier id = Identifier.withDefaultNamespace("test");
        assertFalse(key("x", Style.EMPTY.withFont(new FontDescription.AtlasSprite(id, id)), 3, -1).canBeRemembered());
        assertTrue(key("x", Style.EMPTY.withFont(new FontDescription.Resource(id)), 3, -1).canBeRemembered());
    }

    private TextKey key(String text, Style style, float x, int color) {
        TextKey key = new TextKey();
        key.start(this, x, 0, color, 0, 0);
        fill(key, text, style);
        return key;
    }

    private static void fill(TextKey key, String text, Style style) {
        for (int i = 0; i < text.length(); i++) {
            if (!key.accept(i, style, text.charAt(i))) {
                return;
            }
        }
    }
}
