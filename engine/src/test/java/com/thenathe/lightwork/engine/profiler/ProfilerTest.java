package com.thenathe.lightwork.engine.profiler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfilerTest {
    @Test
    @DisplayName("a sleeping stage and counter record nothing")
    void sleeps() {
        Stage stage = Stage.of("test.sleeping");
        long begun = stage.begin();
        assertEquals(0, begun);
        stage.end(begun);
        assertEquals(new Stage.Times(0, 0, 0), stage.take());

        Counter counter = Counter.of("test.sleeping");
        counter.add();
        assertEquals(0, counter.get());
    }

    @Test
    @DisplayName("counting starts from zero and keeps its counts when it stops")
    void counts() {
        Counter counter = Counter.of("test.counting");
        Counter.count(true);
        counter.add();
        counter.add(4);
        Counter.count(false);
        counter.add();
        assertEquals(5, counter.get());
        Counter.count(true);
        assertEquals(0, counter.get());
        Counter.count(false);
    }

    @Test
    @DisplayName("times are added up and start over when they are taken")
    void addsUp() {
        Stage stage = Stage.of("test.adding");
        stage.add(2_000_000);
        stage.add(5_000_000);
        assertEquals(new Stage.Times(2, 7_000_000, 5_000_000), stage.take());
        assertEquals(new Stage.Times(0, 0, 0), stage.take());
    }

    @Test
    @DisplayName("the file has a line for each stage and the difference for each counter")
    void writesLines() {
        assertEquals(List.of("1.5,stage,frame,2,7.000,5.000,,", "1.5,counter,draws,7,,,,", "1.5,counter,new,3,,,,", "1.5,memory,far land,2,,,64.00,12.50"),
                Profiler.rows(1.5, Map.of("frame", new Stage.Times(2, 7_000_000, 5_000_000)), Map.of("draws", 10L, "new", 3L), Map.of("draws", 3L),
                        List.of(new MemoryLine("far land", 2, 64L << 20, 25L << 19))));
        assertEquals(8, Profiler.HEADER.split(",").length);
    }
}
