package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import org.junit.jupiter.api.Test;

class GamesChartTest {
    private static final long FRAME_NANOS = 10_000_000;

    /** The profiler of the chart isn't emptied between frames, so its sums grow for as long as the chart is open. */
    @Test
    void timesAreThoseOfOneFrameHoweverLongTheChartWasOpen() {
        for (int frames : new int[] {1, 20_000}) {
            GamesChart.OwnWork work = GamesChart.ownWorkIn(new Profile(frames));
            assertEquals(frames, work.frames());
            assertEquals(frames * 0.010, work.seconds(), 1.0e-6);
            assertEquals(2, work.parts().size());

            GamesChart.Work light = work.parts().get(0);
            assertEquals("root.level.Lightwork light", light.name());
            assertEquals(0.4, light.millis(), 1.0e-6);
            assertEquals(4.0, light.percentOfFrame(), 1.0e-6);

            GamesChart.Work shadows = work.parts().get(1);
            assertEquals(1, shadows.depth());
            assertEquals(0.3, shadows.millis(), 1.0e-6);
        }
    }

    /** Frames of ten milliseconds, 0.4 of them Lightwork's. The first entry of each path stands for the path itself. */
    private record Profile(int frames) implements ProfileResults {
        private static final Map<String, List<ResultField>> TIMES = Map.of(
            "root", List.of(field("root", 100.0), field("level", 54.0), field("unspecified", 46.0)),
            "root\u001elevel", List.of(field("level", 54.0), field("Lightwork light", 4.0), field("unspecified", 50.0)),
            "root\u001elevel\u001eLightwork light", List.of(field("Lightwork light", 4.0), field("shadows", 3.0), field("unspecified", 1.0)));

        private static ResultField field(String name, double percentOfFrame) {
            return new ResultField(name, percentOfFrame, percentOfFrame, 1);
        }

        @Override
        public List<ResultField> getTimes(String path) {
            return TIMES.getOrDefault(path, List.of(field(path, 0.0)));
        }

        @Override
        public boolean saveResults(Path file) {
            return false;
        }

        @Override
        public long getStartTimeNano() {
            return 0;
        }

        @Override
        public int getStartTimeTicks() {
            return 0;
        }

        @Override
        public long getEndTimeNano() {
            return frames * FRAME_NANOS;
        }

        @Override
        public int getEndTimeTicks() {
            return frames;
        }

        @Override
        public String getProfilerResults() {
            return "";
        }
    }
}
