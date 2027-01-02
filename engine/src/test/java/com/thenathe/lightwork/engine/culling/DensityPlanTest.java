package com.thenathe.lightwork.engine.culling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.culling.DensityPlan.Mob;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DensityPlanTest {
    private static final DensityTiers HIGH = DensityMode.HIGH.tiers("");

    private static List<Mob> pen(int count, String kind, int firstId, double x) {
        List<Mob> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            mobs.add(new Mob(firstId + i, new UUID(7, firstId + i), kind, x, 8, 8));
        }
        return mobs;
    }

    private static IntSet hide(DensityPlan plan, boolean apart, double cameraX, List<Mob> mobs) {
        return plan.findHidden(HIGH, apart, 2, cameraX, 8, 8, mobs);
    }

    @Test
    @DisplayName("steps are read in any order, and what makes no sense is named")
    void tiers() {
        DensityTiers tiers = DensityTiers.parse(" 32:4 ,16:8,, x:3, 5, 1:2:3, -4:1, 8:-1, 40.5:0");
        assertEquals(List.of("x:3", "5", "1:2:3", "-4:1", "8:-1"), tiers.unreadable());
        assertEquals(DensityTiers.NO_LIMIT, tiers.limitAt(15.9));
        assertEquals(8, tiers.limitAt(16));
        assertEquals(4, tiers.limitAt(40));
        assertEquals(0, tiers.limitAt(1000));
        assertEquals(DensityTiers.NO_LIMIT, DensityTiers.parse("").limitAt(1000));
    }

    @Test
    @DisplayName("fewer are drawn the farther away they are, and those left far away are there close by too")
    void counts() {
        List<Mob> cows = pen(60, "cow", 0, 8);
        IntSet near = hide(new DensityPlan(), true, 24, cows);
        IntSet second = hide(new DensityPlan(), true, 40, cows);
        IntSet third = hide(new DensityPlan(), true, 56, cows);
        IntSet far = hide(new DensityPlan(), true, 88, cows);
        assertEquals(List.of(0, 52, 56, 58), List.of(near.size(), second.size(), third.size(), far.size()));
        assertTrue(third.containsAll(second));
        assertTrue(far.containsAll(third));
    }

    @Test
    @DisplayName("kinds are counted apart or together")
    void kinds() {
        List<Mob> mobs = pen(8, "cow", 0, 8);
        mobs.addAll(pen(8, "sheep", 100, 8));
        assertEquals(0, hide(new DensityPlan(), true, 40, mobs).size());
        assertEquals(8, hide(new DensityPlan(), false, 40, mobs).size());
    }

    @Test
    @DisplayName("newcomers can only take the place of others, never bring somebody back")
    void order() {
        List<Mob> cows = pen(20, "cow", 0, 8);
        IntSet before = hide(new DensityPlan(), true, 40, cows);
        cows.addAll(pen(20, "cow", 50, 8));
        assertTrue(hide(new DensityPlan(), true, 40, cows).containsAll(before));
    }

    @Test
    @DisplayName("mobs and the camera keep their cube until they are the margin outside")
    void margin() {
        DensityPlan plan = new DensityPlan();
        List<Mob> cows = pen(8, "cow", 0, 8);
        cows.addAll(pen(1, "cow", 60, 15.9));
        assertEquals(1, hide(plan, true, 40, cows).size());
        cows.set(8, pen(1, "cow", 60, 17.9).getFirst());
        assertEquals(1, hide(plan, true, 40, cows).size());
        cows.set(8, pen(1, "cow", 60, 18.1).getFirst());
        assertEquals(0, hide(plan, true, 40, cows).size());

        plan = new DensityPlan();
        List<Mob> many = pen(9, "cow", 0, 8);
        assertFalse(hide(plan, true, 33, many).isEmpty());
        assertFalse(hide(plan, true, 30.1, many).isEmpty());
        assertTrue(hide(plan, true, 29.9, many).isEmpty());
        assertTrue(hide(plan, true, 33, many).isEmpty());
        assertFalse(hide(plan, true, 34.1, many).isEmpty());
    }

    @Test
    @DisplayName("cubes work below zero")
    void negative() {
        assertEquals(new DensityPlan.Cube(-1, 0, -2), DensityPlan.Cube.at(-0.5, 0, -16.5));
        assertEquals(0, new DensityPlan.Cube(-1, 0, 0).distanceTo(new DensityPlan.Cube(0, 0, 0)));
        assertEquals(16, new DensityPlan.Cube(-1, 0, 0).distanceTo(new DensityPlan.Cube(1, 0, 0)));
    }
}
