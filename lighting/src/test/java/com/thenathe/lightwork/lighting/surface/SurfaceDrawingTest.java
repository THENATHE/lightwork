package com.thenathe.lightwork.lighting.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SurfaceDrawingTest {
    private static final int THREADS = 4;

    /** The images of the sprites are closed as soon as it returns, so nobody may still be reading one. */
    @Test
    void nothingIsAtWorkAnyMoreOnceItHasFailed() throws Exception {
        var atWork = new AtomicInteger();

        try (var pool = new ForkJoinPool(THREADS)) {
            int left = pool.submit(() -> {
                assertThrows(CancellationException.class, () -> SurfaceDrawing.forEachToTheEnd(IntStream.range(0, 64).boxed().toList(), item -> {
                    atWork.incrementAndGet();

                    try {
                        // the others are in the middle of theirs when the first one gives up
                        Thread.sleep(item % 16 == 0 ? 20 : 200);
                    } catch (InterruptedException interrupted) {
                        throw new IllegalStateException(interrupted);
                    } finally {
                        atWork.decrementAndGet();
                    }

                    throw new CancellationException();
                }));
                return atWork.get();
            }).get();

            assertEquals(0, left);
        }
    }

    @Test
    void doesAllOfThem() {
        var sum = new AtomicInteger();
        SurfaceDrawing.forEachToTheEnd(IntStream.rangeClosed(1, 100).boxed().toList(), sum::addAndGet);
        assertEquals(5050, sum.get());
    }
}
