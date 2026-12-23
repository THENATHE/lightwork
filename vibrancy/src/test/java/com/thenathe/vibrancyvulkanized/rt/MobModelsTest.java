package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MobModelsTest {
    private static final int UNLIMITED = Integer.MAX_VALUE;

    private final MobModels models = new MobModels();

    private MobModel add(Object key, Vec3 position, int quads, float height) {
        MobModel model = models.add(key, position);
        for (int quad = 0; quad < quads; quad++) {
            model.pose.addSolid(new float[] {0, height, 0, 1, height, 0, 1, height, 1, 0, height, 1});
        }
        return model;
    }

    /** One frame with what was already added. Returns what was built. */
    private List<MobModel> build(int mostTriangles) {
        List<MobModel> chosen = models.chooseOutdated(Vec3.ZERO, mostTriangles);
        chosen.forEach(models::onBuilt);
        return chosen;
    }

    @Test
    @DisplayName("a mob is built once and stays as long as its pose does")
    void aMobIsBuiltOnceAndStaysAsLongAsItsPoseDoes() {
        models.begin();
        MobModel cow = add(1, Vec3.ZERO, 3, 1);
        assertFalse(cow.isReady());
        assertEquals(List.of(cow), build(UNLIMITED));
        assertTrue(cow.isReady());

        models.begin();
        assertSame(cow, add(1, Vec3.ZERO, 3, 1));
        assertEquals(List.of(), build(UNLIMITED));

        models.begin();
        add(1, Vec3.ZERO, 3, 1.1F);
        assertEquals(List.of(cow), build(UNLIMITED));
    }

    @Test
    @DisplayName("a mob that only moves isn't built again")
    void aMobThatOnlyMovesIsNotBuiltAgain() {
        models.begin();
        MobModel cow = add(1, Vec3.ZERO, 3, 1);
        build(UNLIMITED);

        models.begin();
        add(1, new Vec3(5, 0, 0), 3, 1);
        assertEquals(List.of(), build(UNLIMITED));
        assertEquals(new Vec3(5, 0, 0), cow.position);
    }

    @Test
    @DisplayName("a mob that is gone or hidden is out of the scene at once and forgotten later")
    void aMobThatIsGoneIsOutOfTheSceneAtOnceAndForgottenLater() {
        models.begin();
        MobModel cow = add(1, Vec3.ZERO, 3, 1);
        build(UNLIMITED);

        List<MobModel> forgotten = new ArrayList<>();
        models.begin();
        models.forgetOld(forgotten::add);
        assertEquals(List.of(), models.present());
        assertEquals(1, models.size());

        for (int frame = 1; frame < MobModels.KEPT_FRAMES; frame++) {
            models.begin();
            models.forgetOld(forgotten::add);
        }
        assertEquals(List.of(), forgotten);
        models.begin();
        models.forgetOld(forgotten::add);
        assertEquals(List.of(cow), forgotten);
        assertEquals(0, models.size());

        models.begin();
        assertNotSame(cow, add(1, Vec3.ZERO, 3, 1));
    }

    @Test
    @DisplayName("nothing stays from another world")
    void nothingStaysFromAnotherWorld() {
        models.begin();
        add(1, Vec3.ZERO, 3, 1);
        List<MobModel> forgotten = new ArrayList<>();
        models.clear(forgotten::add);
        assertEquals(1, forgotten.size());
        assertEquals(0, models.size());
        assertEquals(List.of(), models.present());
    }

    @Test
    @DisplayName("a crowd is spread over frames, new ones first, and everyone gets a turn")
    void aCrowdIsSpreadOverFramesAndEveryoneGetsATurn() {
        int crowd = 100;
        int budget = 60;
        for (int frame = 0; frame < 20; frame++) {
            models.begin();
            for (int mob = 0; mob < crowd; mob++) {
                add(mob, new Vec3(mob % 10, 0, mob / 10), 3, frame);
            }
            List<MobModel> built = build(budget);
            assertEquals(10, built.size());
            assertEquals(crowd - 10, models.waiting());
            assertTrue(built.stream().mapToInt(model -> model.built.triangles()).sum() <= budget);
            if (frame == 9) {
                assertTrue(models.present().stream().allMatch(MobModel::isReady), "all were built once before any was built twice");
            }
        }
        assertTrue(models.present().stream().allMatch(model -> model.lastBuilt > 6), "none is left behind");
    }

    @Test
    @DisplayName("one that is larger than the budget is built alone")
    void oneThatIsLargerThanTheBudgetIsBuiltAlone() {
        models.begin();
        MobModel dragon = add(1, Vec3.ZERO, 500, 1);
        add(2, new Vec3(9, 0, 0), 3, 1);
        assertEquals(List.of(dragon), build(100));
    }

    @Test
    @DisplayName("the parts of a mob are one model")
    void thePartsOfAMobAreOneModel() {
        models.begin();
        MobModel zombie = add(1, Vec3.ZERO, 3, 1);
        assertSame(zombie, add(1, Vec3.ZERO, 2, 2));
        assertEquals(5, zombie.pose.quads());
        assertEquals(1, models.present().size());
    }

    @Test
    @DisplayName("a mob without anything to build is ready")
    void aMobWithoutAnythingToBuildIsReady() {
        models.begin();
        MobModel invisible = models.add(1, Vec3.ZERO);
        assertEquals(List.of(), build(UNLIMITED));
        assertTrue(invisible.isReady());
    }
}
