package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OptimizationTest {
    private enum LeafMode { NONE, HOLLOW, SOLID }

    @TempDir
    Path folder;
    private FakeMods mods;

    @BeforeEach
    void setUp() {
        mods = new FakeMods(folder);
    }

    private Optimization start(Optimization.Builder builder) {
        Optimization row = builder.build();
        new EngineCore(mods, true, Set.of()).register(row);
        return row;
    }

    @SuppressWarnings("unchecked")
    private static void pick(Optimization row, Switch option) {
        ((Setting<Switch>) row.setting()).set(option);
    }

    private static void assertStatus(boolean isActive, RowStatus status, Optimization row) {
        assertEquals(status, row.status());
        assertEquals(isActive, row.isActive());
    }

    @Test
    @DisplayName("a plain row follows its switch")
    void followsItsSwitch() {
        Optimization row = start(Optimization.onOff("row", true));
        assertStatus(true, new RowStatus.On(), row);
        pick(row, Switch.OFF);
        assertStatus(false, new RowStatus.Off(), row);
        assertThrows(IllegalArgumentException.class, () -> pick(row, Switch.AUTOMATIC));
    }

    @Test
    @DisplayName("Automatic gives way to a mod that does the job, and On doesn't")
    void automaticGivesWay() {
        mods.with("lithium", 27);
        Optimization row = start(Optimization.automatic("row").givesWay(StandDown.to("lithium", "Lithium")));
        assertStatus(false, new RowStatus.HandledBy("Lithium"), row);
        pick(row, Switch.ON);
        assertStatus(true, new RowStatus.On(), row);
        pick(row, Switch.OFF);
        assertStatus(false, new RowStatus.Off(), row);
    }

    @Test
    @DisplayName("a row says which mod it can't work without")
    void needsAMod() {
        Optimization row = start(Optimization.onOff("row", true).needs("sodium", "Sodium", "9"));
        assertStatus(false, new RowStatus.Unavailable("needs Sodium 9 or newer"), row);
        row.setUnavailable(null);
        pick(row, Switch.OFF);
        pick(row, Switch.ON);
        assertStatus(false, new RowStatus.Unavailable("needs Sodium 9 or newer"), row);

        mods.with("sodium", 8);
        assertFalse(start(Optimization.onOff("row", true).needs("sodium", "Sodium", "9")).isActive());
        mods.with("sodium", 9);
        assertStatus(true, new RowStatus.On(), start(Optimization.onOff("row", true).needs("sodium", "Sodium", "9")));
    }

    @Test
    @DisplayName("Automatic is on without the mod")
    void automaticIsOnAlone() {
        assertStatus(true, new RowStatus.On(), start(Optimization.automatic("row").givesWay(StandDown.to("lithium", "Lithium"))));
    }

    @Test
    @DisplayName("a plain row gives way even when it is on")
    void plainRowGivesWay() {
        mods.with("blindspot", 1);
        Optimization row = start(Optimization.onOff("row", true).givesWay(StandDown.to("blindspot", "Blindspot")));
        assertStatus(false, new RowStatus.HandledBy("Blindspot"), row);
        pick(row, Switch.ON);
        assertStatus(false, new RowStatus.HandledBy("Blindspot"), row);
    }

    @Test
    @DisplayName("On doesn't win against a mod it clashes with")
    void clashAlwaysWins() {
        mods.with("other", 1);
        Optimization row = start(Optimization.automatic("row").givesWay(StandDown.clashesWith("other", "Other", "seasons change the answer")));
        pick(row, Switch.ON);
        assertStatus(false, new RowStatus.Unavailable("seasons change the answer"), row);
    }

    @Test
    @DisplayName("a row without a measurement is off until the player turns it on")
    void awaitsANumber() {
        Optimization plain = start(Optimization.onOff("plain", false).awaitingNumber());
        assertStatus(false, new RowStatus.AwaitingNumber(), plain);
        pick(plain, Switch.ON);
        assertStatus(true, new RowStatus.On(), plain);
        pick(plain, Switch.OFF);
        assertStatus(false, new RowStatus.Off(), plain);

        Optimization automatic = start(Optimization.automatic("automatic").awaitingNumber());
        assertStatus(false, new RowStatus.AwaitingNumber(), automatic);
        assertThrows(IllegalArgumentException.class, () -> Optimization.onOff("row", true).awaitingNumber().build());
    }

    @Test
    @DisplayName("nothing that changes how the game plays is on by default")
    void behaviourIsOffByDefault() {
        assertThrows(IllegalArgumentException.class, () -> Optimization.onOff("row", true).kind(Optimization.Kind.BEHAVIOUR).build());
        assertThrows(IllegalArgumentException.class, () -> Optimization.automatic("row").kind(Optimization.Kind.BEHAVIOUR).build());
    }

    @Test
    @DisplayName("a row that is fixed at the start says when a restart is needed")
    void waitsForARestart() {
        Optimization row = start(Optimization.onOff("row", true).needsRestart());
        pick(row, Switch.OFF);
        assertStatus(true, new RowStatus.WaitingForRestart(false), row);
        pick(row, Switch.ON);
        assertStatus(true, new RowStatus.On(), row);
    }

    @Test
    @DisplayName("a row whose patches were left out needs a restart to be turned on, but not to be turned off")
    void patchesNeedARestart() {
        Optimization off = start(Optimization.onOff("off", false).mixins("client.Some"));
        pick(off, Switch.ON);
        assertStatus(false, new RowStatus.WaitingForRestart(true), off);

        Optimization on = start(Optimization.onOff("on", true).mixins("client.Other"));
        on.patched();
        on.checkPatches();
        pick(on, Switch.OFF);
        assertStatus(false, new RowStatus.Off(), on);
        pick(on, Switch.ON);
        assertStatus(true, new RowStatus.On(), on);
    }

    @Test
    @DisplayName("a row that is ready while off can be turned on in play, but patches nothing beside a mod it gives way to")
    void readyRowsNeedNoRestart() {
        Optimization off = start(Optimization.automaticButOff("off").mixins("client.Some").readyWhileOff());
        assertTrue(off.needsPatches());
        off.patched();
        off.checkPatches();
        assertStatus(false, new RowStatus.Off(), off);
        pick(off, Switch.ON);
        assertStatus(true, new RowStatus.On(), off);
        pick(off, Switch.OFF);
        assertStatus(false, new RowStatus.Off(), off);

        mods.with("afterburner", 1);
        Optimization yielding = start(Optimization.automatic("yielding").mixins("client.Other").readyWhileOff()
                .givesWay(StandDown.to("afterburner", "Afterburner")));
        assertFalse(yielding.needsPatches());
        pick(yielding, Switch.ON);
        assertStatus(false, new RowStatus.WaitingForRestart(true), yielding);
    }

    @Test
    @DisplayName("a row whose patches never came says so")
    void noticesMissingPatches() {
        Optimization row = start(Optimization.onOff("row", true).mixins("client.Some"));
        row.checkPatches();
        assertStatus(false, new RowStatus.Failed("its patches were not loaded"), row);
    }

    @Test
    @DisplayName("a failed row stays off, with the first reason")
    void staysFailed() {
        Optimization row = start(Optimization.onOff("row", true));
        row.fail("first");
        row.fail("second");
        pick(row, Switch.OFF);
        pick(row, Switch.ON);
        assertStatus(false, new RowStatus.Failed("first"), row);
    }

    @Test
    @DisplayName("a row can become unavailable and come back")
    void unavailable() {
        Optimization row = start(Optimization.onOff("row", true));
        row.setUnavailable("no compute shaders");
        assertStatus(false, new RowStatus.Unavailable("no compute shaders"), row);
        row.setUnavailable(null);
        assertStatus(true, new RowStatus.On(), row);
    }

    @Test
    @DisplayName("listeners hear when it goes on and off, and nothing else")
    void tellsListeners() {
        Optimization row = start(Optimization.automatic("row"));
        int[] calls = {0};
        row.onActiveChange(() -> calls[0]++);
        pick(row, Switch.ON);
        assertEquals(0, calls[0]);
        pick(row, Switch.OFF);
        pick(row, Switch.ON);
        assertEquals(2, calls[0]);
    }

    @Test
    @DisplayName("a row with modes of its own")
    void ownModes() {
        mods.with("moreculling", 1);
        Setting<LeafMode> mode = Setting.choice("culling.leaves.mode", LeafMode.SOLID);
        Optimization row = start(Optimization.choice(mode, option -> option == LeafMode.NONE ? Switch.OFF : Switch.ON)
                .givesWay(StandDown.to("sodium", "Sodium")));
        assertTrue(row.isActive());
        mode.set(LeafMode.NONE);
        assertFalse(row.isActive());
    }

    @Test
    @DisplayName("rows can be turned off from the command line, one by one or together")
    void commandLine() {
        Optimization one = Optimization.onOff("client.one", true).build();
        Optimization two = Optimization.onOff("network.two", true).build();
        Optimization three = Optimization.onOff("network.three", true).build();
        new EngineCore(mods, true, Set.of("client.one", "network.*")).register(one, two, three);
        assertFalse(one.isActive() || two.isActive() || three.isActive());
        assertEquals("unavailable, turned off with lightwork.engine.off", one.status().describe());
        one.setUnavailable("no compute shaders");
        one.setUnavailable(null);
        assertFalse(one.isActive());
        assertEquals("unavailable, turned off with lightwork.engine.off", one.status().describe());
    }

    @Test
    @DisplayName("a dedicated server has no client rows, keeps their values and lists its own")
    void dedicatedServer() throws IOException {
        Files.writeString(folder.resolve("lightwork.json"), "{\"engine\": {\"settings\": {\"client.row\": \"off\", \"server.row\": \"off\"}}}");
        EngineCore core = new EngineCore(mods, false, Set.of());
        Optimization server = Optimization.onOff("server.row", true).side(Optimization.Side.SERVER).build();
        Optimization both = Optimization.onOff("both.row", true).side(Optimization.Side.BOTH).mixins("both.A").clientMixins("both.B").build();
        core.register(Optimization.onOff("client.row", true).build(), server, both);
        assertEquals(List.of(server, both), core.rows());
        assertEquals(List.of("both.A"), both.mixins());
        assertNull(core.row("client.row"));
        core.listRowsInFile();
        String text = Files.readString(folder.resolve("lightwork.json"));
        assertTrue(text.contains("\"client.row\": \"off\""), text);
        assertTrue(text.contains("\"server.row\": \"on, off (now off)\""), text);
    }

    @Test
    @DisplayName("a limitation shows only while the row is on, and doesn't turn it off")
    void hasLimitations() {
        Optimization row = start(Optimization.onOff("row", true));
        row.setLimitation("without water");
        assertStatus(true, new RowStatus.Partly("without water"), row);
        row.fail("an error");
        assertStatus(false, new RowStatus.Failed("an error"), row);

        Optimization off = start(Optimization.onOff("row", false));
        off.setLimitation("without water");
        assertStatus(false, new RowStatus.Off(), off);
        off.setLimitation(null);
        assertStatus(false, new RowStatus.Off(), off);
    }

    @Test
    @DisplayName("a part goes by the switch of its row, and gives way to another mod by itself")
    void partFollowsItsRow() {
        mods.with("polydium", 1);
        Optimization row = Optimization.automatic("row").build();
        Optimization plain = Optimization.onOff("plain", true).partOf(row).build();
        Optimization text = Optimization.automatic("text").givesWay(StandDown.to("polydium", "Polydium")).partOf(row).build();
        EngineCore core = new EngineCore(mods, true, Set.of());
        core.register(row, plain, text);
        assertStatus(true, new RowStatus.On(), plain);
        assertStatus(false, new RowStatus.HandledBy("Polydium"), text);
        assertEquals(new RowStatus.Partly("some of it is handled by Polydium"), row.statusOfRow());

        pick(row, Switch.OFF);
        assertFalse(row.isActive() || plain.isActive() || text.isActive());
        assertEquals(new RowStatus.Off(), row.statusOfRow());
        pick(row, Switch.ON);
        assertTrue(plain.isActive() && text.isActive());
        assertEquals(new RowStatus.On(), row.statusOfRow());

        assertEquals(List.of(plain, text), row.parts());
        assertFalse(plain.hasRow());
        assertEquals(1, core.store().all().size());
    }

    @Test
    @DisplayName("On for a row without Automatic doesn't put its parts ahead of another mod")
    void partOfAPlainRowStillGivesWay() {
        mods.with("scalablelux", 1);
        Optimization row = Optimization.onOff("row", false).build();
        Optimization part = Optimization.automaticButOff("part").givesWay(StandDown.to("scalablelux", "ScalableLux")).partOf(row).build();
        new EngineCore(mods, true, Set.of()).register(row, part);
        assertStatus(false, new RowStatus.Off(), part);
        pick(row, Switch.ON);
        assertStatus(false, new RowStatus.HandledBy("ScalableLux"), part);
    }

    @Test
    @DisplayName("a part can be turned off alone with lightwork.engine.off")
    void partHasItsOwnWayOut() {
        Optimization row = Optimization.automatic("row").build();
        Optimization part = Optimization.automatic("part").partOf(row).build();
        new EngineCore(mods, true, Set.of("part")).register(row, part);
        assertTrue(row.isActive());
        assertFalse(part.isActive());
        assertEquals(new RowStatus.Partly("some of it is unavailable, turned off with lightwork.engine.off"), row.statusOfRow());
    }

    @Test
    @DisplayName("what is always on runs whatever the file says, keeps that value and can be turned off with lightwork.engine.off")
    void alwaysOn() throws IOException {
        String text = "{\"schema\": 16, \"engine\": {\"settings\": {\"row\": \"off\"}}}";
        Files.writeString(folder.resolve("lightwork.json"), text);
        Optimization row = Optimization.automatic("row").alwaysOn().build();
        EngineCore core = new EngineCore(mods, true, Set.of());
        core.register(row);
        assertTrue(row.isActive());
        assertFalse(row.hasRow());
        core.store().save();
        assertTrue(Files.readString(folder.resolve("lightwork.json")).contains("\"row\": \"off\""));

        Optimization stopped = Optimization.automatic("row").alwaysOn().build();
        new EngineCore(mods, true, Set.of("row")).register(stopped);
        assertFalse(stopped.isActive());
    }

    @Test
    @DisplayName("only what is exact and on can do without a switch")
    void alwaysOnHasConditions() {
        assertThrows(IllegalArgumentException.class, () -> Optimization.onOff("row", false).alwaysOn().build());
        assertThrows(IllegalArgumentException.class, () -> Optimization.automaticButOff("row").alwaysOn().build());
        assertThrows(IllegalArgumentException.class, () -> Optimization.onOff("row", true).kind(Optimization.Kind.VISUAL).alwaysOn().build());
        Optimization part = Optimization.onOff("part", true).partOf(Optimization.onOff("row", true).build()).build();
        assertThrows(IllegalArgumentException.class, () -> Optimization.onOff("part_of_a_part", true).partOf(part).build());
    }

    private Optimization startWithParts(String settings, Switch usual) throws IOException {
        Files.writeString(folder.resolve("lightwork.json"), "{\"schema\": 16, \"engine\": {\"settings\": {" + settings + "}}}");
        return startWithParts(usual);
    }

    private Optimization startWithParts(Switch usual) {
        Optimization row = Optimization.onOff("row", usual == Switch.ON).build();
        Optimization part = Optimization.onOff("part", usual == Switch.ON).partOf(row).build();
        EngineCore core = new EngineCore(mods, true, Set.of());
        core.register(row, part);
        core.store().saveIfChanged();
        return row;
    }

    @Test
    @DisplayName("what was chosen for a part when it had a row goes to its row, once and without being lost")
    void takesOverTheChoiceForAPart() throws IOException {
        Optimization row = startWithParts("\"part\": \"off\"", Switch.ON);
        assertEquals(Switch.OFF, row.setting().get());
        assertTrue(Files.readString(folder.resolve("lightwork.json")).contains("\"part\": \"off\""));

        row.setting().reset();
        Files.writeString(folder.resolve("lightwork.json"), Files.readString(folder.resolve("lightwork.json")).replace("\"row\": \"off\"", "\"row\": \"on\""));
        assertEquals(Switch.ON, startWithParts(Switch.ON).setting().get(), "the player's later choice counts");
    }

    @Test
    @DisplayName("a part that was off by default and switched on turns its row on, but never against a choice for the row")
    void takesOverOnlyWhatWasChanged() throws IOException {
        assertEquals(Switch.ON, startWithParts("\"part\": \"on\"", Switch.OFF).setting().get());
        assertEquals(Switch.OFF, startWithParts("\"part\": \"off\"", Switch.OFF).setting().get());
        assertEquals(Switch.ON, startWithParts("\"part\": \"on\"", Switch.ON).setting().get());
        assertEquals(Switch.ON, startWithParts("\"part\": \"off\", \"row\": \"on\"", Switch.ON).setting().get());
    }
}
