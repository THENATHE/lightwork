package com.thenathe.litelights.render.feature.skyfog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.textures.GpuTexture;
import java.lang.reflect.Proxy;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class GameCloudTargetTest {
    private final GameCloudTarget target = new GameCloudTarget();
    private final GpuTexture colour = texture();
    private final GpuTexture depth = texture();

    @Test
    void unknownUntilTheGamesPassBegan() {
        assertFalse(target.isEmpty(colour, depth));
        assertFalse(target.isEmpty(null, null));
        target.began(colour, depth, () -> true);
        assertTrue(target.isEmpty(colour, depth));
    }

    @Test
    void notEmptyOnceSomethingWasDrawnInTheGamesPass() {
        boolean[] drew = {false};
        target.began(colour, depth, () -> !drew[0]);
        assertTrue(target.isEmpty(colour, depth));
        drew[0] = true;
        assertFalse(target.isEmpty(colour, depth));
    }

    @Test
    void writingToEitherHalfEndsIt() {
        target.began(colour, depth, () -> true);
        target.written(depth);
        assertFalse(target.isEmpty(colour, depth));

        target.began(colour, depth, () -> true);
        target.written(colour);
        assertFalse(target.isEmpty(colour, depth));
    }

    @Test
    void writingToOtherTexturesDoesNot() {
        target.began(colour, depth, () -> true);
        target.written(texture());
        target.written(null);
        assertTrue(target.isEmpty(colour, depth));
    }

    @Test
    void anotherTargetIsNotKnownToBeEmpty() {
        target.began(colour, depth, () -> true);
        assertFalse(target.isEmpty(texture(), depth));
        assertFalse(target.isEmpty(colour, texture()));
        assertFalse(target.isEmpty(colour, null));
    }

    @Test
    void onlyTheGamesOwnClearCounts() {
        assertTrue(GameCloudTarget.isGamesClear(new Vector4f(0.0f), 0.0));
        assertFalse(GameCloudTarget.isGamesClear(new Vector4f(0.0f, 0.0f, 0.0f, 1.0f), 0.0));
        assertFalse(GameCloudTarget.isGamesClear(new Vector4f(0.1f, 0.0f, 0.0f, 0.0f), 0.0));
        assertFalse(GameCloudTarget.isGamesClear(new Vector4f(0.0f), 1.0));
    }

    private static GpuTexture texture() {
        return (GpuTexture) Proxy.newProxyInstance(GpuTexture.class.getClassLoader(), new Class<?>[] {GpuTexture.class}, (proxy, method, arguments) -> null);
    }
}
