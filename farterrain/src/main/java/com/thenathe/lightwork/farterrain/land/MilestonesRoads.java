package com.thenathe.lightwork.farterrain.land;

import com.thenathe.lightwork.farterrain.seed.CellRoads;
import com.thenathe.milestones.api.RoadPlans;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Milestones' planned roads and village streets, asked of the integrated server's own Milestones
 * through its public API ({@code RoadPlans.within}, Milestones 0.4.2). The only class that names
 * Milestones', loaded only when Milestones is installed ({@link RoadSource#forWorld}).
 *
 * <p>The call never waits and is safe from any thread; roads that weren't planned yet are planned
 * for it on Milestones' own planning threads, exactly as the first chunk near them would have them
 * planned, and saved, so asking changes nothing about what generates.
 */
final class MilestonesRoads implements RoadSource {
    /** Asked this far past a cell's edges, so a road whose banks reach in from beside it is told too. */
    private static final int ASKED_PAST = CellRoads.MARGIN + 4;

    private final ServerLevel level;

    private MilestonesRoads(ServerLevel level) {
        this.level = level;
    }

    static RoadSource of(ServerLevel level) {
        // Fails here, not at the first question, where Milestones is older than its road plans.
        RoadPlans.Line.class.getName();
        return new MilestonesRoads(level);
    }

    @Override
    public CompletableFuture<CellRoads> ask(int cellX, int cellZ) {
        int minX = cellX * CellRoads.CELL;
        int minZ = cellZ * CellRoads.CELL;
        BoundingBox area = new BoundingBox(minX - ASKED_PAST, level.getMinY(), minZ - ASKED_PAST,
            minX + CellRoads.CELL - 1 + ASKED_PAST, level.getMaxY(), minZ + CellRoads.CELL - 1 + ASKED_PAST);
        return RoadPlans.within(level, area).thenApply(planned -> cut(cellX, cellZ, planned));
    }

    private static CellRoads cut(int cellX, int cellZ, RoadPlans.Area planned) {
        if (planned.roads().isEmpty() && planned.streets().isEmpty()) {
            return CellRoads.NOTHING;
        }
        List<CellRoads.Run> roads = new ArrayList<>(planned.roads().size());
        for (RoadPlans.Line line : planned.roads()) {
            roads.add(new CellRoads.Run(line.width(), 0, line.xs().length, line.xs(), line.zs(), line.feet(), line.kinds(),
                line.pavingAtStart(), line.pavingAtEnd()));
        }
        List<CellRoads.Streets> streets = new ArrayList<>(planned.streets().size());
        for (RoadPlans.Streets village : planned.streets()) {
            int[] boxes = new int[village.columns().size() * 4];
            int at = 0;
            for (BoundingBox box : village.columns()) {
                boxes[at++] = box.minX();
                boxes[at++] = box.minZ();
                boxes[at++] = box.maxX();
                boxes[at++] = box.maxZ();
            }
            streets.add(new CellRoads.Streets(boxes, village.paving()));
        }
        return CellRoads.clip(cellX, cellZ, roads, streets);
    }
}
